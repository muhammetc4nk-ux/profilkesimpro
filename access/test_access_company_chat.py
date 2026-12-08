import base64
import hashlib
import http.client
import importlib.util
import io
import json
import tempfile
import threading
import unittest
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from unittest.mock import patch
from urllib.parse import urlencode

import company_chat
import server


class CompanyChatTest(unittest.TestCase):
    origin = 'https://optiprofil.test'
    users = ('owner@gmail.com', 'member@gmail.com', 'outsider@gmail.com')
    password = 'chat-test-password'

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        fast_digest = patch.object(server, 'digest_password', lambda value, salt:
                                   hashlib.sha256(salt + value.encode()).digest())
        fast_digest.start()
        self.addCleanup(fast_digest.stop)
        self.codes = {}
        self.app = server.Access(Path(folder.name) / 'access.sqlite3', self.origin, self.users[0],
                                 mailer=self.codes.__setitem__, registration_notifier=lambda *args: None)
        self.cookies = []
        for index, email in enumerate(self.users):
            company = ('Işık Cam', 'Çağrı Yapı', 'Üçüncü Bayi')[index]
            challenge, message = self.app.register(
                email, self.password, notice_version=server.REGISTRATION_NOTICE_VERSION,
                profile=(company, f'Test{index}', f'GizliSoyad{index}') if index != 2 else None)
            self.assertTrue(challenge, message)
            self.assertTrue(self.app.verify(challenge, self.codes[email]))
            self.app.change_access(email, 'approve')
            device = str(index) * 43
            token, message = self.app.login(email, self.password, device)
            self.assertTrue(token, message)
            self.cookies.append(f'__Host-px-session={token}; __Host-px-device={device}')
        self.service = server.build_server(self.app, port=0)
        thread = threading.Thread(target=self.service.serve_forever, kwargs={'poll_interval': .05})
        thread.start()
        self.addCleanup(self.service.server_close)
        self.addCleanup(thread.join)
        self.addCleanup(self.service.shutdown)

    def http(self, path, user=None, data=None, *, origin=None):
        headers = {}
        if user is not None:
            headers['Cookie'] = self.cookies[user]
        if data is not None:
            headers['Origin'] = origin or self.origin
            headers['Content-Type'] = 'application/json' if isinstance(data, dict) else 'application/x-www-form-urlencoded'
        conn = http.client.HTTPConnection('127.0.0.1', self.service.server_port, timeout=4)
        try:
            conn.request('GET' if data is None else 'POST', path,
                         json.dumps(data, ensure_ascii=True) if isinstance(data, dict) else data,
                         headers=headers)
            response = conn.getresponse()
            body = response.read()
            if 'application/json' in response.getheader('Content-Type', ''):
                body = json.loads(body)
            return response.status, body
        finally:
            conn.close()

    def action(self, user, action, **fields):
        return self.http('/api/chat', user, {'action': action, **fields})

    def api(self, user, **query):
        return self.http('/api/chat?' + urlencode(query), user)

    def profile(self, user):
        status, result = self.api(user, view='profile')
        self.assertEqual(status, 200)
        return result['profile']

    def test_registration_requires_fields_then_binds_names_to_verification(self):
        fields = {'email': 'signup@gmail.com', 'password': self.password, 'password_repeat': self.password,
                  'registration_notice': server.REGISTRATION_NOTICE_VERSION, 'app': 'android'}
        status, page = self.http('/register', data=urlencode(fields))
        self.assertEqual(status, 200)
        self.assertIn('Bayi / firma adı alanını'.encode(), page)
        self.assertNotIn(fields['email'], self.codes)
        fields.update(company='Ada Cam', first_name='Deniz', last_name='Duman')
        self.assertIn('Gmail adresine doğrulama kodu gönderildi'.encode(),
                      self.http('/register', data=urlencode(fields))[1])
        with self.app.db() as db:
            self.assertIsNone(db.execute('SELECT email FROM chat_profiles WHERE email=?',
                                         (fields['email'],)).fetchone())
            challenge = db.execute('SELECT company,first_name,last_name FROM chat_signup').fetchone()
            self.assertEqual(tuple(challenge), ('Ada Cam', 'Deniz', 'Duman'))

    def test_private_chat_requires_accepted_friendship_and_isolated_thread(self):
        self.assertEqual(self.http('/chat')[0], 303)
        self.assertEqual(self.api(None, view='messages')[0], 401)
        self.assertEqual(self.http('/api/chat', 0, {'action': 'send'}, origin='https://elsewhere.test')[0], 403)
        self.assertEqual(self.http('/chat?app=android', 0)[0], 200)
        self.assertIn(b'/mobile/ready', self.http('/chat?app=android', 0)[1])

        first, second = [self.profile(user)['id'] for user in (0, 1)]
        self.assertIsNone(self.profile(2))
        self.assertEqual(self.api(2, view='messages')[0], 409)
        self.assertEqual(self.action(2, 'profile', company='Üçüncü Bayi',
                                     first_name='Arda', last_name='GizliSoyad2')[0], 200)
        outsider = self.profile(2)['id']
        results = self.api(0, view='people', q='çağrı')[1]['directory']
        self.assertEqual(results, [{'id': second, 'company': 'Çağrı Yapı',
                                    'first_name': 'Test1', 'has_avatar': False, 'status': 'none'}])
        self.assertEqual(self.action(0, 'send', peer=second, message='Merhaba')[0], 403)
        self.assertEqual(self.action(0, 'request', peer=second)[0], 200)
        self.assertEqual(self.action(0, 'accept', peer=second)[0], 409)
        self.assertEqual(self.api(1, view='people')[1]['friends'][0]['status'], 'received')
        self.assertEqual(self.action(1, 'accept', peer=first)[0], 200)
        self.assertEqual(self.action(0, 'send', peer=second, message='Özel ölçü görüşmesi')[0], 200)
        self.assertEqual(self.action(0, 'send', message='Genel mesaj')[0], 429)
        received = self.api(1, view='messages', peer=first)[1]['messages']
        self.assertEqual([message['body'] for message in received], ['Özel ölçü görüşmesi'])
        self.assertNotIn('last_name', received[0]['author'])
        self.assertNotIn('email', received[0]['author'])
        self.assertEqual(self.api(2, view='messages', peer=first)[0], 403)
        self.assertEqual(self.api(2, view='messages', peer=second)[0], 403)
        self.assertEqual(self.api(2, view='messages')[1]['messages'], [])
        self.assertEqual(self.api(1, view='messages', peer=outsider)[0], 403)
        self.assertEqual(self.action(1, 'remove', peer=first)[0], 200)
        self.assertEqual(self.api(0, view='messages', peer=second)[0], 403)

    def test_automatic_filter_and_server_cooldown_are_shared(self):
        profile_id = self.profile(0)['id']
        for content in ('S.İ.K.T.İ.R', 'p0rn0', 'Siyaset konuşalım', 'AK Parti için oy ver',
                        'cinsel içerik', 'p o r n o'):
            self.assertEqual(self.action(0, 'send', message=content)[0], 422, content)
        self.assertFalse(company_chat.blocked('Kapı sıkışıyor, iki kanatlı cam balkon montajı.'))
        started = 1_800_000_000_000
        with patch.object(company_chat.time, 'time_ns', return_value=started * 1_000_000):
            with ThreadPoolExecutor(max_workers=3) as pool:
                results = list(pool.map(lambda _: self.action(0, 'send', message='Kapı ölçüsü 1400 mm.'), range(3)))
        self.assertCountEqual([status for status, _ in results], [200, 429, 429])
        with patch.object(company_chat.time, 'time_ns', return_value=(started + 19_999) * 1_000_000):
            self.assertEqual(self.action(0, 'send', message='Bir saniye önce')[1]['retry_after'], 1)
        with patch.object(company_chat.time, 'time_ns', return_value=(started + 20_000) * 1_000_000):
            self.assertEqual(self.action(0, 'send', message='Tam zamanında')[0], 200)
        messages = self.api(1, view='messages')[1]['messages']
        self.assertEqual([item['author']['id'] for item in messages], [profile_id, profile_id])
        self.assertEqual([item['body'] for item in messages], ['Kapı ölçüsü 1400 mm.', 'Tam zamanında'])

    @unittest.skipUnless(importlib.util.find_spec('PIL'), 'Pillow is installed in the deployed containers')
    def test_avatar_is_private_to_members_normalized_and_removable(self):
        from PIL import Image
        with io.BytesIO() as photo:
            Image.new('RGB', (640, 480), 'red').save(photo, 'PNG')
            data = 'data:image/png;base64,' + base64.b64encode(photo.getvalue()).decode()
        member = self.profile(0)['id']
        route = '/chat/avatar/' + member
        self.assertEqual(self.action(0, 'avatar', image='data:image/png;base64,PHN2Zz4=')[0], 400)
        self.assertEqual(self.action(0, 'avatar', image=data)[0], 200)
        self.assertEqual(self.http(route)[0], 401)
        self.assertEqual(self.http(route, 2)[0], 403)
        status, jpeg = self.http(route, 1)
        self.assertEqual(status, 200)
        with Image.open(io.BytesIO(jpeg)) as image:
            self.assertEqual((image.format, image.size), ('JPEG', (320, 240)))
        self.assertEqual(self.action(0, 'avatar', image='')[0], 200)
        self.assertEqual(self.http(route, 1)[0], 404)
