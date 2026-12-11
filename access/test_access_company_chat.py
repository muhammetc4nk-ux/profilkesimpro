import base64
import hashlib
import http.client
import importlib.util
import io
import json
import os
import shutil
import subprocess
import wave
import tempfile
import threading
import unittest
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime
from pathlib import Path
from unittest.mock import patch
from urllib.parse import urlencode

import chat_backup
import chat_media
import company_chat
import server
import support_whatsapp


class CompanyChatTest(unittest.TestCase):
    origin = 'https://optiprofil.test'
    users = ('owner@gmail.com', 'member@gmail.com', 'outsider@gmail.com')
    password = 'Chat-test-password1'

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

    def http(self, path, user=None, data=None, *, origin=None, account=None):
        headers = {}
        if user is not None:
            headers['Cookie'] = self.cookies[user]
        if account is not None:
            headers['X-ProfilX-Account'] = account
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

    def group(self, creator=0, members=(1,), name='Montaj Ekibi'):
        status, data = self.action(creator, 'group_create', name=name,
                                   members=[self.profile(user)['id'] for user in members])
        self.assertEqual(status, 200, data)
        return data['group']['id']

    def test_registration_requires_fields_then_binds_names_to_verification(self):
        fields = {'email': 'signup@gmail.com', 'password': self.password, 'password_repeat': self.password,
                  'registration_notice': server.REGISTRATION_NOTICE_VERSION, 'app': 'android'}
        status, page = self.http('/register', data=urlencode(fields))
        self.assertEqual(status, 200)
        self.assertIn('Bayi / firma adı alanını'.encode(), page)
        self.assertNotIn(fields['email'], self.codes)
        fields.update(company='Ada Cam', first_name='Deniz', last_name='Duman')
        _, page = self.http('/register?app=android')
        self.assertIn(server.REGISTRATION_PASSWORD_RULE.encode(), page)
        self.assertIn(b'id="auth-photo" type="file"', page)
        for password in ('kucuk-harfler1', 'Buyuk-harfler', 'BuyukHarfler1'):
            self.assertEqual(self.app.register(fields['email'], password,
                                              notice_version=server.REGISTRATION_NOTICE_VERSION),
                             (None, server.REGISTRATION_PASSWORD_RULE))
        weak = 'yalniz-harfler'
        _, page = self.http('/register', data=urlencode({**fields, 'password': weak, 'password_repeat': weak}))
        self.assertIn(server.REGISTRATION_PASSWORD_RULE.encode(), page)
        self.assertNotIn(fields['email'], self.codes)
        self.assertIn('Gmail adresine doğrulama kodu gönderildi'.encode(),
                      self.http('/register', data=urlencode(fields))[1])
        with self.app.db() as db:
            self.assertIsNone(db.execute('SELECT email FROM chat_profiles WHERE email=?',
                                         (fields['email'],)).fetchone())
            challenge = db.execute('SELECT company,first_name,last_name FROM chat_signup').fetchone()
            self.assertEqual(tuple(challenge), ('Ada Cam', 'Deniz', 'Duman'))

    @unittest.skipUnless(importlib.util.find_spec('PIL'), 'Pillow is installed in the deployed containers')
    def test_registration_photo_is_normalized_and_attached_after_verification(self):
        fields = {'email': 'photosignup@gmail.com', 'password': self.password, 'password_repeat': self.password,
                  'registration_notice': server.REGISTRATION_NOTICE_VERSION,
                  'company': 'Ada Cam', 'first_name': 'Deniz', 'last_name': 'Duman'}
        invalid = self.http('/register', data=urlencode({**fields, 'avatar': 'data:image/png;base64,invalid'}))[1]
        self.assertIn('Fotoğraf açılamadı'.encode(), invalid)
        self.assertNotIn(fields['email'], self.codes)
        from PIL import Image
        photo = io.BytesIO()
        Image.new('RGB', (500, 260), '#229944').save(photo, 'PNG')
        fields['avatar'] = 'data:image/png;base64,' + base64.b64encode(photo.getvalue()).decode()
        register = self.app.register
        issued = []

        def capture(*args, **kwargs):
            result = register(*args, **kwargs)
            issued.append(result[0])
            return result

        with patch.object(self.app, 'register', side_effect=capture):
            self.assertIn('Gmail adresine doğrulama kodu gönderildi'.encode(),
                          self.http('/register', data=urlencode(fields))[1])
        with self.app.db() as db:
            self.assertIsNone(db.execute('SELECT email FROM chat_profiles WHERE email=?',
                                         (fields['email'],)).fetchone())
            self.assertEqual(db.execute('SELECT COUNT(*) FROM chat_signup_avatars').fetchone()[0], 1)
        self.assertTrue(self.app.verify(issued[0], self.codes[fields['email']]))
        with self.app.db() as db:
            avatar = db.execute('SELECT avatar FROM chat_profiles WHERE email=?', (fields['email'],)).fetchone()['avatar']
            self.assertEqual(db.execute('SELECT COUNT(*) FROM chat_signup_avatars').fetchone()[0], 0)
        with Image.open(io.BytesIO(avatar)) as saved:
            self.assertEqual((saved.format, saved.width), ('JPEG', 320))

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
        self.assertEqual(results, [{'id': second, 'company': 'ÇAĞRI YAPI',
                                    'first_name': 'Test1', 'has_avatar': False, 'chat_available': True,
                                    'status': 'none'}])
        self.assertEqual(self.action(0, 'send', peer=second, message='Merhaba')[0], 403)
        self.assertEqual(self.action(0, 'request', peer=second)[0], 200)
        self.assertEqual(self.action(0, 'accept', peer=second)[0], 409)
        self.assertEqual(self.api(1, view='people')[1]['friends'][0]['status'], 'received')
        self.assertEqual(self.action(1, 'accept', peer=first)[0], 200)
        self.assertEqual(self.action(0, 'send', peer=second, message='Özel ölçü görüşmesi')[0], 200)
        self.assertEqual(self.action(0, 'send', message='Genel mesaj')[0], 404)
        received = self.api(1, view='messages', peer=first)[1]['messages']
        self.assertEqual([message['body'] for message in received], ['Özel ölçü görüşmesi'])
        self.assertNotIn('last_name', received[0]['author'])
        self.assertNotIn('email', received[0]['author'])
        self.assertEqual(self.api(2, view='messages', peer=first)[0], 403)
        self.assertEqual(self.api(2, view='messages', peer=second)[0], 403)
        self.assertEqual(self.api(2, view='messages')[0], 404)
        self.assertEqual(self.api(1, view='messages', peer=outsider)[0], 403)
        self.assertEqual(self.action(1, 'remove', peer=first)[0], 200)
        self.assertEqual(self.api(0, view='messages', peer=second)[0], 403)

    def test_message_reads_are_scoped_to_the_reader_and_room(self):
        owner, member = (self.profile(index)['id'] for index in (0, 1))
        group = self.group()
        self.assertEqual(self.action(0, 'request', peer=member)[0], 200)
        self.assertEqual(self.action(1, 'accept', peer=owner)[0], 200)
        self.assertEqual(self.action(0, 'send', peer=member, message='Özel mesaj')[0], 200)
        private = self.api(1, view='messages', peer=owner)[1]['messages'][0]['id']
        self.assertEqual(self.action(1, 'mark_read', peer=group, message_ids=[private])[0], 200)
        self.assertNotIn('seen', self.api(0, view='messages', peer=member)[1]['messages'][0])
        for _ in range(2):
            self.assertEqual(self.action(1, 'mark_read', peer=owner, message_ids=[private])[0], 200)
        self.assertTrue(self.api(0, view='messages', peer=member)[1]['messages'][0]['seen'])
        self.assertNotIn('seen', self.api(1, view='messages', peer=owner)[1]['messages'][0])

    def test_automatic_filter_still_applies_without_message_wait(self):
        group = self.group()
        profile_id = self.profile(0)['id']
        for content in ('S.İ.K.T.İ.R', 'p0rn0', 'Siyaset konuşalım', 'AK Parti için oy ver',
                        'cinsel içerik', 'p o r n o'):
            self.assertEqual(self.action(0, 'send', peer=group, message=content)[0], 422, content)
        self.assertFalse(company_chat.blocked('Kapı sıkışıyor, iki kanatlı cam balkon montajı.'))
        with patch.object(company_chat.time, 'time_ns', return_value=1_800_000_000_000_000_000):
            with ThreadPoolExecutor(max_workers=3) as pool:
                results = list(pool.map(lambda _: self.action(0, 'send', peer=group, message='Kapı ölçüsü 1400 mm.'), range(3)))
        self.assertEqual([status for status, _ in results], [200, 200, 200])
        self.assertTrue(all('retry_after' not in result for _, result in results))
        messages = self.api(1, view='messages', peer=group)[1]['messages']
        self.assertEqual([item['author']['id'] for item in messages], [profile_id] * 3)

    def test_message_permission_and_block_cover_direct_group_notices_and_calls(self):
        owner, member = self.profile(0)['id'], self.profile(1)['id']
        group = self.group()
        self.assertEqual(self.action(1, 'send', peer=owner, message='Ölçü hazır.')[0], 403)
        self.assertEqual(self.action(0, 'message_permission', mode='everyone')[0], 200)
        self.assertEqual(self.action(1, 'send', peer=owner, message='Ölçü hazır.')[0], 200)
        self.assertIn(member, [row['id'] for row in self.api(0, view='private_contacts')[1]['friends']])
        self.assertEqual(self.action(1, 'send', peer=group, message='Dosya hazır.')[0], 200)
        self.assertEqual(self.action(1, 'call_start', peer=owner)[0], 200)
        self.assertEqual(self.action(0, 'block', peer=member)[0], 200)
        self.assertEqual(self.api(0, view='settings')[1]['blocked'][0]['id'], member)
        self.assertEqual(self.api(0, view='messages', peer=member)[0], 403)
        self.assertEqual(self.api(0, view='messages', peer=group)[1]['messages'], [])
        self.assertEqual(self.api(0, view='notices')[1]['entries'], [])
        self.assertEqual(self.api(0, view='call_history')[1]['entries'], [])
        self.assertEqual(self.action(1, 'send', peer=owner, message='Başka ölçü.')[0], 403)
        self.assertEqual(self.action(1, 'call_start', peer=owner)[0], 403)
        self.assertEqual(self.action(0, 'unblock', peer=member)[0], 200)
        self.assertEqual(self.action(1, 'send', peer=owner, message='Yeni ölçü.')[0], 200)

    @unittest.skipUnless(importlib.util.find_spec('PIL'), 'Pillow is installed in the deployed containers')
    def test_group_photo_is_editable_by_creator_and_application_owner(self):
        from PIL import Image
        photo = io.BytesIO()
        Image.new('RGB', (48, 48), '#234566').save(photo, 'PNG')
        image = 'data:image/png;base64,' + base64.b64encode(photo.getvalue()).decode()
        group = self.group(1, (0,))
        self.assertEqual(self.action(1, 'group_photo', peer=group, image=image)[0], 200)
        self.assertTrue(self.api(0, view='group', peer=group)[1]['group']['has_avatar'])
        self.assertEqual(self.action(1, 'group_photo', peer=company_chat.COMPANY_GROUP, image=image)[0], 403)
        self.assertEqual(self.action(0, 'group_photo', peer=company_chat.COMPANY_GROUP, image=image)[0], 200)
        self.assertTrue(self.api(1, view='group', peer=company_chat.COMPANY_GROUP)[1]['group']['has_avatar'])
        self.assertEqual(self.action(0, 'group_photo', peer=group, image='')[0], 200)

    def test_shop_address_and_site_are_openable_and_can_be_cleared(self):
        member = self.profile(1)['id']
        fields = {'company': 'Ada Cam', 'first_name': 'Deniz', 'last_name': 'Duman'}
        self.assertEqual(self.action(1, 'profile', **fields, shop_location='Üsküdar, İstanbul',
                                     website='example.com/profil')[0], 200)
        profile = self.api(0, view='public_profile', peer=member)[1]['profile']
        self.assertEqual(profile['website'], 'https://example.com/profil')
        self.assertTrue(profile['map_url'].startswith('https://www.google.com/maps/search/?'))
        self.assertIn('%C3%9Csk%C3%BCdar', profile['map_url'])
        self.assertEqual(self.action(1, 'profile', **fields, shop_location='https://example.com/maps')[0], 400)
        self.assertEqual(self.action(1, 'profile', **fields, website='javascript:alert(1)')[0], 400)
        link = 'https://maps.app.goo.gl/SampleMap123'
        self.assertEqual(self.action(1, 'profile', **fields, shop_location=link)[0], 200)
        self.assertEqual(self.api(1, view='profile')[1]['profile']['map_url'], link)
        self.assertEqual(self.api(1, view='profile')[1]['profile']['website'], 'https://example.com/profil')
        self.assertEqual(self.action(1, 'profile', **fields, shop_location='', website='')[0], 200)
        self.assertEqual(self.api(0, view='public_profile', peer=member)[1]['profile']['map_url'], '')

    def test_auth_pages_show_optiprofil_and_link_to_support(self):
        for path in ('/login', '/register', '/verify'):
            for suffix in ('', '?app=android'):
                with self.subTest(path=path, suffix=suffix):
                    status, page = self.http(path + suffix)
                    self.assertEqual(status, 200)
                    self.assertIn(b'class="auth-kicker">OptiProfil</span>', page)
                    self.assertNotIn(b'<strong>ProfilX</strong>', page)
                    self.assertIn(f'href="/support{suffix}">Destek hattına yaz</a>'.encode(), page)
                    self.assertLess(page.index(b'id="auth-support-title"'), page.index(b'class="auth-form"'))

    def test_support_only_shows_registered_identity_for_authenticated_visitor(self):
        status, anonymous = self.http('/support')
        self.assertEqual(status, 200)
        self.assertIn(b'data-email=""', anonymous)
        self.assertIn(b'1.000 TL', anonymous)
        status, signed_in = self.http('/support?app=android', 1)
        self.assertEqual(status, 200)
        self.assertIn(b'data-email="member@gmail.com"', signed_in)
        self.assertIn(b'data-name="Test1 GizliSoyad1"', signed_in)
        self.assertEqual(self.http('/support-assets/assistant.js')[0], 200)

    def test_support_handoff_uses_authenticated_identity_and_prepared_transcript(self):
        payload = {'email': 'spoofed@gmail.com', 'name': 'Spoofed', 'messages': [
            {'role': 'user', 'text': 'Özel talebim var.'},
            {'role': 'assistant', 'text': 'Bu talep için bir yanıt bulamadım.'},
        ]}
        self.assertEqual(self.http('/api/support-handoff', data=payload)[0], 401)
        with patch.object(support_whatsapp, 'settings', return_value=None):
            self.assertEqual(self.http('/api/support-handoff', 1, payload)[0], 503)
        config = ('12345', 'test-token', 'profilx_test')
        with patch.object(support_whatsapp, 'settings', return_value=config), \
             patch.object(support_whatsapp, 'deliver') as send:
            self.assertEqual(self.http('/api/support-handoff', 1, payload, origin='https://other.invalid')[0], 403)
            self.assertEqual(self.http('/api/support-handoff', 1, {'messages': []})[0], 400)
            self.assertEqual(self.http('/api/support-handoff', 1, payload), (200, {'accepted': True}))
            send.assert_called_once_with(config, 'Test1 GizliSoyad1', 'member@gmail.com',
                                         'Kullanıcı: Özel talebim var. | Asistan: Bu talep için bir yanıt bulamadım.')

    def test_whatsapp_template_repeats_identity_across_ordered_parts(self):
        name = 'Örnek Kişi'
        email = 'sample@gmail.com'
        conversation = 'Çizim ' * 130
        with patch.object(support_whatsapp, 'urlopen') as provider:
            provider.return_value.__enter__.return_value.read.return_value = b'{"messages":[{"id":"test"}]}'
            support_whatsapp.deliver(('12345', 'test-token', 'profilx_test'), name, email, conversation)
        parts = []
        for index, call in enumerate(provider.call_args_list, 1):
            request = call.args[0]
            payload = json.loads(request.data)
            self.assertEqual(payload['to'], '905302668452')
            self.assertEqual(payload['template']['language'], {'code': 'tr'})
            values = [field['text'] for field in payload['template']['components'][0]['parameters']]
            self.assertEqual(values[:2], [name, email])
            prefix = f'[{index}/{provider.call_count}] '
            self.assertTrue(values[2].startswith(prefix))
            parts.append(values[2][len(prefix):])
        self.assertEqual(''.join(parts), conversation)

    def test_only_empty_duplicate_company_chat_is_hidden(self):
        group = self.group(name='Firmalar Arası Sohbet')
        regular = self.group()
        groups = lambda: [item['id'] for item in self.api(1, view='private_contacts')[1]['groups']]
        self.assertEqual(set(groups()), {company_chat.COMPANY_GROUP, regular})
        self.assertEqual(self.action(0, 'send', peer=group, message='Montaj ölçüsü hazır.')[0], 200)
        self.assertIn(group, groups())

    def test_groups_are_private_and_managed_by_creator_and_application_owner(self):
        self.assertEqual(self.action(2, 'profile', company='Ada Cam', first_name='Ada', last_name='Test')[0], 200)
        owner, member, outsider = [self.profile(user)['id'] for user in (0, 1, 2)]
        group = self.group(1, (2,))
        for user in (0, 1, 2):
            listed = next(item for item in self.api(user, view='private_contacts')[1]['groups']
                          if item['id'] == group)
            self.assertEqual(listed['id'], group)
            self.assertEqual(listed['manage'], user != 2)
        self.assertEqual(self.action(2, 'group_edit', peer=group, name='Yeni ad')[0], 403)
        self.assertEqual(self.action(1, 'group_edit', peer=group, name='Montaj Ekibi')[1]['group']['name'],
                         'Montaj Ekibi')
        self.assertEqual(self.action(0, 'group_edit', peer=group, name='Proje Ekibi')[1]['group']['name'],
                         'Proje Ekibi')
        attachment = self.attachment(b'Olcu 120 cm', 'text/plain', 'olcu.txt')
        self.assertEqual(self.action(2, 'send', peer=group, message='Ölçü 120 cm', attachment=attachment)[0], 200)
        message = self.api(0, view='messages', peer=group)[1]['messages'][0]
        self.assertEqual(message['body'], 'Ölçü 120 cm')
        route = '/chat/attachment/' + message['id']
        self.assertEqual(self.http(route, 2)[0], 200)
        notice = self.api(1, view='notices')[1]['entries'][0]
        self.assertEqual(notice['peer'], group)
        self.assertEqual(notice['preview'], 'Ölçü 120 cm')
        self.assertEqual(self.action(1, 'group_remove', peer=group, member=outsider)[0], 200)
        groups = self.api(2, view='private_contacts')[1]['groups']
        self.assertEqual([group['id'] for group in groups], [company_chat.COMPANY_GROUP])
        self.assertTrue(groups[0]['community'])
        self.assertFalse(groups[0]['manage'])
        self.assertEqual(self.api(2, view='messages', peer=group)[0], 404)
        self.assertEqual(self.http(route, 2)[0], 404)
        self.assertEqual(self.action(2, 'retract', message_id=message['id'])[0], 404)
        self.assertEqual(self.action(2, 'send', peer=group, message='Merhaba')[0], 404)
        self.assertEqual(self.action(2, 'general_call_join', peer=group, video=True)[0], 404)
        self.assertEqual(self.action(0, 'group_add', peer=group, member=outsider)[0], 200)
        self.assertEqual(self.action(0, 'group_remove', peer=group, member=member)[0], 200)
        self.assertEqual(self.api(1, view='group', peer=group)[0], 404)
        self.assertEqual(self.action(0, 'group_add', peer=group, member=owner)[0], 200)

    def test_legacy_general_messages_are_unavailable(self):
        member = self.profile(1)['id']
        with self.app.db() as db:
            db.execute("INSERT INTO chat_messages VALUES(?,?,NULL,'general','Eski mesaj',?)",
                       ('a' * 32, member, company_chat.interaction.now_ms()))
        self.assertEqual(self.api(0, view='messages')[0], 404)
        self.assertEqual(self.action(0, 'backup_create')[1]['count'], 0)
        self.assertEqual(self.api(0, view='notices')[1]['entries'], [])

    def test_private_history_clear_hides_old_messages_only_for_the_requester(self):
        owner, peer = [self.profile(user)['id'] for user in (0, 1)]
        self.assertEqual(self.action(0, 'request', peer=peer)[0], 200)
        self.assertEqual(self.action(1, 'accept', peer=owner)[0], 200)
        self.assertEqual(self.action(1, 'send', peer=owner, message='Eski özel mesaj')[0], 200)
        old = self.api(0, view='messages', peer=peer)[1]['messages'][0]['id']
        self.assertEqual(self.action(0, 'backup_create')[1]['count'], 1)
        self.assertEqual(self.action(0, 'clear_private', peer=peer)[0], 200)
        self.assertEqual(self.api(0, view='messages', peer=peer, q='Eski')[1]['messages'], [])
        self.assertEqual(self.api(1, view='messages', peer=owner)[1]['messages'][0]['id'], old)
        self.assertEqual(self.api(0, view='backup')[1]['count'], 0)
        self.assertEqual(self.action(0, 'backup_restore')[1]['restored'], 0)
        self.assertFalse(any(item['kind'] == 'message' for item in self.api(0, view='notices')[1]['entries']))
        self.assertEqual(self.action(0, 'send', peer=peer, message='Yanıt', reply_to=old)[0], 404)
        self.assertEqual(self.action(1, 'send', peer=owner, message='Yeni özel mesaj', reply_to=old)[0], 200)
        messages = self.api(0, view='messages', peer=peer)[1]['messages']
        self.assertEqual([item['body'] for item in messages], ['Yeni özel mesaj'])
        self.assertNotIn('reply', messages[0])

    def test_private_chat_selector_lists_only_eligible_accepted_friends(self):
        first, second = [self.profile(user)['id'] for user in (0, 1)]
        self.assertEqual(self.action(0, 'request', peer=second)[0], 200)
        self.assertEqual(self.api(0, view='private_contacts')[1]['friends'], [])
        self.assertEqual(self.action(1, 'accept', peer=first)[0], 200)
        listing = self.api(0, view='private_contacts')[1]
        self.assertEqual([person['id'] for person in listing['friends']], [second])
        self.assertEqual(listing['directory'], [])

    def test_pending_friend_count_and_push_are_scoped_to_recipient(self):
        first, second = self.profile(0)['id'], self.profile(1)['id']
        self.assertEqual(self.api(1, view='friend_requests'), (200, {'pending': 0}))
        with patch.object(company_chat.chat_push, 'wake') as wake:
            self.assertEqual(self.action(0, 'request', peer=second)[0], 200)
            self.assertEqual(self.action(0, 'request', peer=second)[0], 200)
            wake.assert_called_once()
            with self.app.db() as db:
                self.assertEqual(db.execute('SELECT subject FROM chat_notices WHERE recipient=? AND kind=?',
                                            (second, 'friend_request')).fetchone()['subject'],
                                 wake.call_args.args[1])
        self.assertFalse(wake.call_args.kwargs['broadcast'])
        subject = wake.call_args.args[1]
        push = company_chat.chat_push
        token = 'android-test:' + 'r' * 45
        self.assertEqual(self.http('/api/chat', 1, {'action': 'push_token', 'token': token},
                                   account=self.users[1])[0], 200)
        with patch.object(push, 'bearer', return_value=('test-project', 'test-token')), \
                patch.object(push, 'urlopen') as dispatch:
            self.assertTrue(push.SLOTS.acquire(blocking=False))
            push.deliver(self.app, subject)
            dispatch.assert_called_once()
            payload = json.loads(dispatch.call_args.args[0].data)['message']
            self.assertEqual(payload['token'], token)
            self.assertEqual(payload['android']['priority'], 'high')
            self.assertEqual(payload['data']['recipient'], second)
            self.assertEqual(payload['data']['kind'], 'friend_request')
            self.assertEqual(set(payload['data']), {'type', 'event', 'recipient', 'kind', 'created'})
        self.assertEqual(self.api(0, view='friend_requests'), (200, {'pending': 0}))
        self.assertEqual(self.api(1, view='friend_requests'), (200, {'pending': 1}))
        self.assertEqual(self.action(1, 'accept', peer=first)[0], 200)
        self.assertEqual(self.api(1, view='friend_requests'), (200, {'pending': 0}))

    def test_latest_notices_stay_visible_after_a_full_page(self):
        sender, recipient = [self.profile(user)['id'] for user in (0, 1)]
        timestamp = company_chat.interaction.now_ms() - 200
        with self.app.db() as db:
            for index in range(103):
                identifier = f'{index:032x}'
                db.execute('INSERT INTO chat_notices VALUES(?,?,?,?,?,?)',
                           (identifier, identifier, 'friend_request', sender, recipient, timestamp + index))
        self.assertEqual(self.api(1, view='notices')[1]['entries'][-1]['id'], f'{99:032x}')
        recent = self.api(1, view='notices', recent='1')[1]['entries']
        self.assertEqual(len(recent), 100)
        self.assertEqual(recent[0]['id'], f'{102:032x}')
        self.assertEqual(recent[-1]['id'], f'{3:032x}')

    def test_notice_dismissals_are_per_account_and_leave_new_notices_visible(self):
        self.assertEqual(self.action(2, 'profile', company='Ada Cam', first_name='Deniz', last_name='Test')[0], 200)
        group = self.group(members=(1, 2))
        self.assertEqual(self.action(0, 'send', peer=group, message='İlk bildirim')[0], 200)
        self.assertEqual(self.action(0, 'send', peer=group, message='İkinci bildirim')[0], 200)
        entries = self.api(1, view='notices')[1]['entries']
        self.assertEqual(len(entries), 2)
        notice = entries[0]['id']
        self.assertEqual(self.action(1, 'dismiss_notice', id=notice)[0], 200)
        self.assertEqual(self.api(1, view='notices', event=notice)[1]['entries'], [])
        self.assertEqual(len(self.api(1, view='notices')[1]['entries']), 1)
        self.assertEqual(self.action(1, 'clear_notices')[0], 200)
        self.assertEqual(self.api(1, view='notices')[1]['entries'], [])
        self.assertEqual(len(self.api(2, view='notices')[1]['entries']), 2)
        self.assertEqual(len(self.api(1, view='messages', peer=group)[1]['messages']), 2)
        self.assertEqual(self.action(0, 'send', peer=group, message='Yeni bildirim')[0], 200)
        self.assertEqual(len(self.api(1, view='notices')[1]['entries']), 1)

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


    @unittest.skipUnless(importlib.util.find_spec('PIL'), 'Pillow is installed in the deployed containers')
    def test_status_views_and_privacy_are_enforced_on_media_and_avatars(self):
        from PIL import Image

        self.assertEqual(self.action(2, 'profile', company='Ada Cam', first_name='Ada', last_name='Test')[0], 200)
        owner, friend, other = [self.profile(user)['id'] for user in (0, 1, 2)]
        for user, peer in ((1, friend), (2, other)):
            self.assertEqual(self.action(0, 'request', peer=peer)[0], 200)
            self.assertEqual(self.action(user, 'accept', peer=owner)[0], 200)
        with io.BytesIO() as photo:
            Image.new('RGB', (64, 64), 'green').save(photo, 'PNG')
            image = self.attachment(photo.getvalue(), 'image/png', 'durum.png')
        self.assertEqual(self.action(0, 'avatar', image='data:image/png;base64,' + image['data'])[0], 200)
        self.assertEqual(self.action(0, 'privacy_save', scope='status', mode='except', people=[other])[0], 200)
        self.assertEqual(self.action(0, 'privacy_save', scope='avatar', mode='only', people=[other])[0], 200)
        avatar = '/chat/avatar/' + owner
        self.assertEqual(self.http(avatar, 0)[0], 200)
        self.assertEqual(self.http(avatar, 1)[0], 404)
        self.assertEqual(self.http(avatar, 2)[0], 200)
        self.assertFalse(self.api(1, view='public_profile', peer=owner)[1]['profile']['has_avatar'])
        self.assertTrue(self.api(2, view='public_profile', peer=owner)[1]['profile']['has_avatar'])
        self.assertEqual(self.action(0, 'status_publish', text='Yeni fotoğraf', media=image)[0], 200)
        entry = self.api(1, view='statuses')[1]['statuses'][0]
        self.assertFalse(entry['seen'])
        self.assertNotIn('body', entry)
        self.assertEqual(self.api(2, view='statuses')[1]['statuses'], [])
        created = entry['created']
        self.assertEqual(self.action(2, 'status_open', author=owner, created=created)[0], 404)
        opened = self.action(0, 'status_open', author=owner, created=created)[1]['status']
        media = '/chat/status-media/' + opened['media']['id']
        self.assertEqual(self.api(0, view='status_viewers', created=created)[1]['viewers'], [])
        self.assertEqual(self.http(media, 1)[0], 404)
        for _ in range(2):
            self.assertEqual(self.action(1, 'status_open', author=owner, created=created)[0], 200)
        self.assertEqual(self.http(media, 1)[0], 200)
        self.assertEqual(self.http(media, 2)[0], 404)
        self.assertTrue(self.api(1, view='statuses')[1]['statuses'][0]['seen'])
        self.assertEqual(self.api(1, view='status_viewers', created=created)[0], 404)
        viewers = self.api(0, view='status_viewers', created=created)[1]['viewers']
        self.assertEqual([viewer['id'] for viewer in viewers], [friend])
        self.assertEqual(self.action(0, 'privacy_save', scope='status', mode='only', people=[other])[0], 200)
        self.assertEqual(self.http(media, 1)[0], 404)
        self.assertEqual(self.action(1, 'status_open', author=owner, created=created)[0], 404)
        self.assertEqual(self.action(2, 'status_open', author=owner, created=created)[0], 200)
        self.assertEqual(self.http(media, 2)[0], 200)
        self.assertEqual(self.action(0, 'status_publish', text='Yeni paylaşım')[0], 200)
        new = self.api(0, view='statuses')[1]['statuses'][0]
        self.assertNotEqual(new['created'], created)
        self.assertEqual(self.api(0, view='status_viewers', created=new['created'])[1]['viewers'], [])
        self.assertEqual(self.http(media, 2)[0], 404)

    @staticmethod
    def attachment(data, mime, name):
        return {'mime': mime, 'name': name, 'data': base64.b64encode(data).decode()}

    def test_group_and_private_documents_keep_room_permissions(self):
        member, friend = [self.profile(user)['id'] for user in (0, 1)]
        self.assertEqual(self.action(2, 'profile', company='Bayii', first_name='Ada', last_name='Özel')[0], 200)
        group = self.group(members=(1, 2))
        self.assertEqual(self.action(0, 'request', peer=friend)[0], 200)
        self.assertEqual(self.action(1, 'accept', peer=member)[0], 200)
        document = self.attachment('Cam ölçüsü 1500 mm'.encode(), 'text/plain', 'Kesim Ölçüsü.txt')
        self.assertEqual(self.action(1, 'send', peer=group, attachment=document)[0], 200)
        self.assertEqual(self.action(0, 'send', peer=friend, attachment=document,
                                     link='https://example.com/olcu')[0], 200)
        self.assertEqual(self.action(0, 'send', peer=group, message='Tekrar')[0], 200)
        private = self.api(1, view='messages', peer=member)[1]['messages'][0]
        self.assertEqual(private['attachment'], {'kind': 'document', 'name': 'Kesim Ölçüsü.txt'})
        self.assertEqual(private['link'], 'https://example.com/olcu')
        route = '/chat/attachment/' + private['id']
        self.assertEqual(self.http(route)[0], 401)
        self.assertEqual(self.http(route, 2)[0], 404)
        self.assertEqual(self.http(route, 1), (200, 'Cam ölçüsü 1500 mm'.encode()))
        general = next(item for item in self.api(2, view='messages', peer=group)[1]['messages'] if 'attachment' in item)
        self.assertNotEqual(private['id'], general['id'])
        self.assertEqual(self.http('/chat/attachment/' + general['id'], 2)[0], 200)
        self.assertEqual(self.action(1, 'remove_attachment', message_id=private['id'])[0], 404)
        self.assertEqual(self.action(0, 'remove_attachment', message_id=private['id'])[0], 200)
        self.assertEqual(self.http(route, 1)[0], 404)

    def test_insults_and_prohibited_links_and_document_text_are_rejected(self):
        group = self.group()
        for payload, expected in (
            ({'message': 'Sen aptalsın'}, 422),
            ({'link': 'https://xnxx.com/video'}, 422),
            ({'message': 'Kontrol et www.xnxx.com/video'}, 422),
            ({'message': 'https://example.com/%2570%256f%2572%256e%256f'}, 422),
            ({'link': 'javascript:alert(1)'}, 400),
            ({'link': 'https://example.com@evils.example/a'}, 400),
            ({'attachment': self.attachment(b'Genel secim kampanyasi', 'text/plain', 'liste.txt')}, 422),
        ):
            self.assertEqual(self.action(0, 'send', peer=group, **payload)[0], expected, payload.keys())
        self.assertEqual(self.api(1, view='messages', peer=group)[1]['messages'], [])
        self.assertEqual(self.action(0, 'send', peer=group, link='example.com/katalog')[0], 200)
        self.assertEqual(self.api(1, view='messages', peer=group)[1]['messages'][0]['link'],
                         'https://example.com/katalog')

    @unittest.skipUnless(importlib.util.find_spec('PIL'), 'Pillow is installed in the deployed containers')
    def test_media_requires_review_and_is_not_visible_after_rejection_or_failure(self):
        group = self.group()
        from PIL import Image
        with io.BytesIO() as photo:
            Image.new('RGB', (320, 240), 'blue').save(photo, 'PNG')
            file = self.attachment(photo.getvalue(), 'image/png', 'çekim.png')
        with patch.object(self.app, 'chat_media_verdict', side_effect=('blocked', 'unavailable', 'allowed')) as review:
            self.assertEqual(self.action(0, 'send', peer=group, attachment=file)[0], 400)
            review.assert_not_called()
            self.assertEqual(self.action(0, 'send', peer=group, attachment=file, review=True)[0], 422)
            self.assertEqual(self.action(0, 'send', peer=group, attachment=file, review=True)[0], 503)
            self.assertEqual(self.api(1, view='messages', peer=group)[1]['messages'], [])
            self.assertEqual(self.action(0, 'send', peer=group, attachment=file, review=True)[0], 200)
            self.assertEqual(review.call_args.args[0].mime, 'image/jpeg')
        sent = self.api(1, view='messages', peer=group)[1]['messages'][0]
        self.assertEqual(sent['attachment']['kind'], 'image')
        status, data = self.http('/chat/attachment/' + sent['id'], 1)
        self.assertEqual(status, 200)
        self.assertTrue(data.startswith(bytes.fromhex('ffd8')))

    @unittest.skipUnless(shutil.which('ffmpeg'), 'ffmpeg is installed in the deployed containers')
    def test_audio_is_sanitized_and_playable_with_byte_ranges(self):
        group = self.group()
        with io.BytesIO() as audio:
            with wave.open(audio, 'wb') as writer:
                writer.setparams((1, 2, 8000, 0, 'NONE', 'not compressed'))
                writer.writeframes(b'\x00\x00' * 8000)
            attachment = self.attachment(audio.getvalue(), 'audio/wav', 'merhaba.wav')
        with patch.object(self.app, 'chat_media_verdict', return_value='allowed'):
            self.assertEqual(self.action(0, 'send', peer=group, attachment=attachment, review=True)[0], 200)
        sent = self.api(1, view='messages', peer=group)[1]['messages'][0]
        self.assertEqual(sent['attachment']['kind'], 'audio')
        route = '/chat/attachment/' + sent['id']
        status, audio = self.http(route, 1)
        self.assertEqual(status, 200)
        with wave.open(io.BytesIO(audio)) as reader:
            self.assertEqual(reader.getframerate(), chat_media.AUDIO_RATE)
        conn = http.client.HTTPConnection('127.0.0.1', self.service.server_port, timeout=4)
        try:
            conn.request('GET', route, headers={'Cookie': self.cookies[1], 'Range': 'bytes=0-3'})
            response = conn.getresponse()
            self.assertEqual(response.status, 206)
            self.assertEqual(response.read(), b'RIFF')
        finally:
            conn.close()

    @unittest.skipUnless(importlib.util.find_spec('pypdf'), 'pypdf is installed in the deployed containers')
    def test_pdf_preserves_pages_and_strips_javascript_and_embeds(self):
        group = self.group()
        from pypdf import PdfReader, PdfWriter
        writer = PdfWriter()
        writer.add_blank_page(100, 200)
        writer.add_js('app.alert(1)')
        writer.add_attachment('data.txt', b'attached')
        with io.BytesIO() as stream:
            writer.write(stream)
            payload = self.attachment(stream.getvalue(), 'application/pdf', 'cizim.pdf')
        with patch.object(self.app, 'chat_media_verdict', return_value='allowed'):
            self.assertEqual(self.action(0, 'send', peer=group, attachment=payload, review=True)[0], 200)
        sent = self.api(1, view='messages', peer=group)[1]['messages'][0]
        status, pdf = self.http('/chat/attachment/' + sent['id'], 1)
        self.assertEqual(status, 200)
        reader = PdfReader(io.BytesIO(pdf))
        self.assertEqual(len(reader.pages), 1)
        self.assertNotIn('/Names', reader.root_object)
        self.assertNotIn('/OpenAction', reader.root_object)


    def test_moderation_provider_is_fail_closed(self):
        media = chat_media.Attachment('image', 'ornek.jpg', 'image/jpeg', b'synthetic fixture')
        with patch.dict(os.environ, {'PROFILX_GEMINI_API_KEY': ''}):
            self.assertEqual(self.app.chat_media_verdict(media), 'unavailable')
        with patch.dict(os.environ, {'PROFILX_GEMINI_API_KEY': 'test-only'}):
            with patch.object(server, 'gemini_inline', side_effect=[
                server.GeminiContentBlocked('safety'),
                ValueError('truncated'),
                {'verdict': 'unexpected'},
                {'verdict': 'uncertain'},
                {'verdict': 'allowed'},
            ]):
                actual = [self.app.chat_media_verdict(media) for _ in range(5)]
        self.assertEqual(actual, ['blocked', 'unavailable', 'unavailable', 'uncertain', 'allowed'])

    def test_profile_mentions_replies_and_retraction_are_room_scoped(self):
        member, friend = [self.profile(user)['id'] for user in (0, 1)]
        self.assertEqual(self.action(2, 'profile', company='Üçüncü Firma', first_name='Ada',
                                     last_name='Kaya', city='İstanbul', district='Küçükçekmece')[0], 200)
        group = self.group(members=(1, 2))
        target = self.profile(2)['id']
        visible = self.api(0, view='public_profile', peer=target)[1]['profile']
        self.assertEqual((visible['city'], visible['district']), ('İstanbul', 'Küçükçekmece'))
        self.assertNotIn('last_name', visible)
        self.assertTrue(self.api(1, view='public_profile', peer=member)[1]['profile']['admin'])
        self.assertNotIn('admin', visible)
        self.assertEqual(self.action(0, 'send', peer=group, message='Ölçü @Ada', mentions=[target])[0], 200)
        message = self.api(1, view='messages', peer=group)[1]['messages'][0]
        self.assertEqual(self.api(2, view='notices')[1]['entries'][0]['kind'], 'mention')
        self.assertEqual(len(self.api(2, view='notices')[1]['entries']), 1)
        self.assertEqual(self.api(1, view='notices')[1]['entries'][0]['kind'], 'message')
        self.assertEqual(self.action(0, 'request', peer=friend)[0], 200)
        self.assertEqual(self.action(1, 'accept', peer=member)[0], 200)
        self.assertEqual(self.action(1, 'send', peer=member, message='Kaç mm?', reply_to=message['id'])[0], 404)
        self.assertEqual(self.action(1, 'send', peer=member, message='@Ada merhaba', mentions=[target])[0], 403)
        self.assertEqual(self.action(1, 'send', peer=group, message='Kaç mm?', reply_to=message['id'])[0], 200)
        self.assertEqual(self.action(1, 'retract', message_id=message['id'])[0], 404)
        self.assertEqual(self.action(0, 'retract', message_id=message['id'])[0], 200)
        history = self.api(2, view='messages', peer=group)[1]
        self.assertIn(message['id'], history['retracted'])
        self.assertEqual(history['messages'][0]['body'], '')
        self.assertTrue(history['messages'][1]['reply']['retracted'])
        self.assertEqual(history['messages'][1]['reply']['body'], '')
        self.assertFalse(any(event['kind'] == 'mention' for event in self.api(2, view='notices')[1]['entries']))

    def test_notification_mutes_are_independent_and_keep_the_journal(self):
        group = self.group()
        caller, callee = [self.profile(user)['id'] for user in (0, 1)]
        self.assertEqual(self.action(0, 'request', peer=callee)[0], 200)
        self.assertEqual(self.action(1, 'accept', peer=caller)[0], 200)
        for scope, kind in (('group', 'messages'), ('private', 'calls')):
            self.assertEqual(self.action(1, 'notification_mute', scope=scope, kind=kind, muted=True)[0], 200)
        self.assertEqual(self.api(1, view='notification_mutes')[1]['mutes'],
                         {'group_messages': True, 'private_calls': True})
        self.assertEqual(self.api(0, view='notification_mutes')[1]['mutes'], {})
        self.assertEqual(self.action(1, 'notification_mute', scope='general', kind='calls', muted='true')[0], 400)
        token = 'android-test:' + 'm' * 45
        self.assertEqual(self.http('/api/chat', 1, {'action': 'push_token', 'token': token},
                                   account=self.users[1])[0], 200)

        push = company_chat.chat_push
        with patch.object(push, 'bearer', return_value=('test-project', 'test-token')), \
                patch.object(push, 'urlopen') as dispatch, patch.object(push, 'wake') as wake:
            for fields, expected in (({'peer': group}, False), ({'peer': callee}, True)):
                status, _ = self.action(0, 'send', message='Merhaba', **fields)
                self.assertEqual(status, 200)
                self.assertTrue(push.SLOTS.acquire(blocking=False))
                push.deliver(self.app, wake.call_args.args[1])
                self.assertEqual(dispatch.called, expected)
                dispatch.reset_mock()

        offer = 'v=0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\n'
        status, call = self.action(0, 'call_start', peer=callee, offer=offer)
        self.assertEqual(status, 200)
        self.assertIsNone(self.api(1, view='calls')[1]['call'])
        self.assertEqual(self.api(1, view='calls', call=call['id'])[1]['call']['offer'], offer)
        journal = self.api(1, view='notices', recent=1)[1]['entries']
        delivery = self.api(1, view='notices')[1]['entries']
        self.assertEqual({item['kind'] for item in journal}, {'call', 'message', 'friend_request'})
        self.assertEqual([(item['kind'], item['peer']) for item in delivery
                          if item['kind'] in ('call', 'message')], [('message', caller)])
        self.assertEqual(self.action(1, 'notification_mute', scope='private', kind='calls', muted=False)[0], 200)
        self.assertEqual(self.api(1, view='calls')[1]['call']['id'], call['id'])

    def test_group_call_links_all_joined_members_without_private_friendship(self):
        self.assertEqual(self.action(2, 'profile', company='Dış Firma', first_name='Ada', last_name='Aydın')[0], 200)
        group = self.group(members=(1, 2))
        other_group = self.group()
        self.assertEqual(self.action(1, 'notification_mute', scope='group', kind='calls', muted=True)[0], 200)
        status, result = self.action(0, 'general_call_join', peer=group, video=True)
        self.assertEqual(status, 200)
        room = result['room']['id']
        self.assertIsNone(self.api(1, view='general_call', peer=other_group)[1]['room'])
        self.assertFalse(any(row['kind'] == 'general_call' for row in self.api(1, view='notices')[1]['entries']))
        self.assertTrue(any(row['kind'] == 'general_call' for row in self.api(2, view='notices')[1]['entries']))
        self.assertEqual(self.api(1, view='general_call', peer=group)[1]['room']['calls'], [])
        status, result = self.action(1, 'general_call_join', peer=group, room=room)
        self.assertEqual(status, 200)
        self.assertTrue(result['room']['video'])
        link = result['room']['calls'][0]['id']
        self.assertIsNone(self.api(0, view='calls')[1]['call'])
        self.assertEqual(self.api(2, view='call_ice', call=link)[0], 404)
        audio = 'v=0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\n'
        video = audio + 'm=video 9 UDP/TLS/RTP/SAVPF 96\r\n'
        self.assertEqual(self.action(1, 'call_offer', id=link, offer=video)[0], 200)
        self.assertEqual(self.action(0, 'call_answer', id=link, answer=video)[0], 200)
        self.assertEqual(self.api(1, view='general_call', peer=group)[1]['room']['calls'][0]['answer'], video)
        status, third = self.action(2, 'general_call_join', peer=group, room=room)
        self.assertEqual(status, 200)
        self.assertEqual(third['room']['count'], 3)
        self.assertEqual(len(third['room']['calls']), 2)
        self.assertEqual(self.action(1, 'general_call_ping', peer=group, room=room)[0], 200)
        self.assertEqual(self.action(1, 'general_call_leave', peer=group, room=room)[0], 200)
        remaining = self.api(0, view='general_call', peer=group)[1]['room']
        self.assertEqual((remaining['count'], len(remaining['calls'])), (2, 1))
        self.assertEqual(self.api(0, view='call_ice', call=link)[0], 404)
        self.assertEqual(self.action(0, 'general_call_leave', peer=group, room=room)[0], 200)
        self.assertEqual(self.action(2, 'general_call_leave', peer=group, room=room)[0], 200)
        self.assertIsNone(self.api(1, view='general_call', peer=group)[1]['room'])
        self.assertEqual(self.action(1, 'general_call_join', peer=group, room=room)[0], 409)
        self.assertEqual(self.action(1, 'general_call_join', peer=group, video=False)[1]['room']['video'], False)

    def test_calls_require_friendship_and_only_callee_can_answer(self):
        member, friend = [self.profile(user)['id'] for user in (0, 1)]
        self.assertEqual(self.action(2, 'profile', company='Dış Firma', first_name='Ada', last_name='Aydın')[0], 200)
        offer = 'v=0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\n'
        self.assertEqual(self.action(0, 'call_start', peer=friend, offer=offer)[0], 403)
        self.assertEqual(self.action(0, 'request', peer=friend)[0], 200)
        self.assertEqual(self.action(1, 'accept', peer=member)[0], 200)
        self.assertEqual(self.action(0, 'call_start', peer=friend, offer=offer+'m=application 9 UDP/DTLS/SCTP webrtc-datachannel')[0], 400)
        status, result = self.action(0, 'call_start', peer=friend, offer=offer)
        self.assertEqual(status, 200)
        call = result['id']
        self.assertEqual(self.api(2, view='calls', call=call)[0], 404)
        self.assertEqual(self.action(0, 'call_answer', id=call, answer=offer)[0], 409)
        incoming = self.api(1, view='calls')[1]['call']
        self.assertEqual((incoming['id'], incoming['offer'], incoming['incoming']), (call, offer, True))
        notices = self.api(1, view='notices')[1]['entries']
        self.assertTrue(any(item['kind'] == 'friend_request' for item in notices))
        notice = next(item for item in notices if item['kind'] == 'call')
        self.assertTrue(notice['ringing'])
        self.assertEqual(self.api(2, view='notices', event=notice['id'])[1]['entries'], [])
        self.assertEqual(self.action(1, 'call_answer', id=call, answer=offer)[0], 200)
        self.assertEqual(self.api(0, view='calls', call=call)[1]['call']['answer'], offer)
        self.assertEqual(self.action(1, 'call_end', id=call)[0], 200)
        self.assertEqual(self.api(0, view='calls', call=call)[1]['call']['status'], 'finished')
        self.assertEqual(self.api(1, view='notices', event=notice['id'])[1]['entries'], [])

    def test_video_call_requires_matching_media_and_accepts_video_candidates(self):
        caller, callee = [self.profile(user)['id'] for user in (0, 1)]
        self.assertEqual(self.action(0, 'request', peer=callee)[0], 200)
        self.assertEqual(self.action(1, 'accept', peer=caller)[0], 200)
        audio = 'v=0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\n'
        video = audio + 'm=video 9 UDP/TLS/RTP/SAVPF 96\r\n'
        status, result = self.action(0, 'call_start', peer=callee)
        self.assertEqual(status, 200)
        call = result['id']
        self.assertEqual(self.action(0, 'call_offer', id=call, offer=video)[0], 200)
        incoming = self.api(1, view='calls', call=call)[1]['call']
        self.assertTrue(incoming['video'])
        self.assertEqual(incoming['offer'], video)
        candidate = {'candidate': 'candidate:1 1 UDP 1 127.0.0.1 9 typ host',
                     'sdpMid': '1', 'sdpMLineIndex': 1}
        self.assertEqual(self.action(0, 'call_candidates', id=call, candidates=[candidate])[0], 200)
        self.assertEqual(self.api(1, view='calls', call=call)[1]['call']['candidates'], [candidate])
        self.assertEqual(self.action(1, 'call_answer', id=call, answer=audio)[0], 400)
        self.assertEqual(self.action(1, 'call_answer', id=call, answer=video)[0], 200)

    def test_incoming_call_rings_before_network_offer_and_push_targets_its_recipient(self):
        caller, callee = [self.profile(user)['id'] for user in (0, 1)]
        self.assertEqual(self.action(0, 'request', peer=callee)[0], 200)
        self.assertEqual(self.action(1, 'accept', peer=caller)[0], 200)
        token = 'android-test:' + 'c' * 45
        self.assertEqual(self.http('/api/chat', 1, {'action': 'push_token', 'token': token},
                                   account=self.users[1]), (200, {'ok': True, 'profile_id': callee}))
        self.assertEqual(self.http('/api/chat', 0, {'action': 'push_token', 'token': token + 'a'},
                                   account=self.users[0])[0], 200)
        status, started = self.action(0, 'call_start', peer=callee)
        self.assertEqual(status, 200)
        call_id = started['id']
        incoming = self.api(1, view='calls')[1]['call']
        self.assertTrue(incoming['incoming'])
        self.assertIsNone(incoming['offer'])
        self.assertEqual(started['ice'], self.api(1, view='calls')[1]['ice'])
        offer = 'v=0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\n'
        self.assertEqual(self.action(1, 'call_answer', id=call_id, answer=offer)[0], 409)
        self.assertEqual(self.action(1, 'call_offer', id=call_id, offer=offer)[0], 409)
        push = company_chat.chat_push
        with patch.object(push, 'bearer', return_value=('test-project', 'test-token')), \
                patch.object(push, 'urlopen') as dispatch:
            self.assertTrue(push.SLOTS.acquire(blocking=False))
            push.deliver(self.app, call_id)
            dispatch.assert_called_once()
            payload = json.loads(dispatch.call_args.args[0].data)['message']
            self.assertEqual(payload['token'], token)
            self.assertEqual(payload['data']['recipient'], callee)
            self.assertEqual(payload['data']['call'], call_id)
            self.assertEqual(payload['data']['caller'], caller)
            self.assertEqual(payload['data']['caller_name'], self.profile(0)['first_name'])
            self.assertEqual(payload['data']['caller_company'], self.profile(0)['company'])
            self.assertNotIn('last_name', payload['data'])
            self.assertEqual(payload['android']['priority'], 'high')
            self.assertNotIn('notification', payload)
        self.assertEqual(self.action(0, 'call_offer', id=call_id, offer=offer)[0], 200)
        self.assertEqual(self.api(1, view='calls')[1]['call']['offer'], offer)
        self.assertEqual(self.action(1, 'call_answer', id=call_id, answer=offer)[0], 200)

    def test_turn_credentials_are_short_lived_and_scoped_to_call_participants(self):
        caller, callee = [self.profile(user)['id'] for user in (0, 1)]
        self.assertEqual(self.action(2, 'profile', company='Başka Firma', first_name='Ada', last_name='Soyad')[0], 200)
        self.assertEqual(self.action(0, 'request', peer=callee)[0], 200)
        self.assertEqual(self.action(1, 'accept', peer=caller)[0], 200)
        turn = company_chat.interaction
        turn.turnix_credentials.cache_clear()
        self.addCleanup(turn.turnix_credentials.cache_clear)
        config = {'PROFILX_TURNIX_API_TOKEN': 'provider-test-only'}
        with patch.dict(os.environ, config), patch.object(turn, 'HTTPSConnection') as connection, \
                patch.object(turn, 'warm_call_ice') as warm:
            call = self.action(0, 'call_start', peer=callee)[1]
            self.assertTrue(call['managed_turn'])
            self.assertEqual([entry.args for entry in warm.call_args_list],
                             [(call['id'], caller), (call['id'], callee)])
            self.assertEqual(self.api(2, view='call_ice', call=call['id'])[0], 404)
            connection.assert_not_called()
            endpoint = connection.return_value
            response = endpoint.getresponse.return_value
            response.status = 200
            valid_url = 'turns:eu-west.turnix.io:443?transport=tcp'

            def provider_result(username):
                return json.dumps({'iceServers': [{'urls': [valid_url, 'turn:eu-west.turnix.io:53',
                                                           'turn:other.example:443'],
                                                  'username': username, 'credential': 'temporary-password'}]}).encode()

            response.read.side_effect = [provider_result('caller-token'), provider_result('callee-token')]
            status, caller_ice = self.api(0, view='call_ice', call=call['id'])
            self.assertEqual(status, 200)
            status, callee_ice = self.api(1, view='call_ice', call=call['id'])
            self.assertEqual(status, 200)
            self.assertEqual(caller_ice['ice'][-1]['username'], 'caller-token')
            self.assertEqual(callee_ice['ice'][-1]['username'], 'callee-token')
            self.assertEqual(callee_ice['ice'][-1]['urls'], [valid_url])
            self.assertNotIn(config['PROFILX_TURNIX_API_TOKEN'], json.dumps(caller_ice))
            self.assertEqual(self.api(0, view='call_ice', call=call['id']), (200, caller_ice))
            self.assertEqual(connection.call_count, 2)
            self.assertEqual(endpoint.request.call_args.args, ('POST', '/api/v1/credentials/ice'))
            self.assertEqual(json.loads(endpoint.request.call_args.kwargs['body'])['ttl'], 14_400)
            self.assertEqual(self.action(0, 'call_end', id=call['id'])[0], 200)
            self.assertEqual(self.api(1, view='call_ice', call=call['id'])[0], 409)
            self.assertEqual(connection.call_count, 2)

            next_call = self.action(0, 'call_start', peer=callee)[1]['id']
            response.status = 503
            with self.assertLogs(level='WARNING'):
                self.assertEqual(self.api(0, view='call_ice', call=next_call), (200, {'ice': turn.ice_servers()}))

    def test_call_candidates_are_streamed_only_to_the_other_participant(self):
        caller, callee = [self.profile(user)['id'] for user in (0, 1)]
        self.assertEqual(self.action(0, 'request', peer=callee)[0], 200)
        self.assertEqual(self.action(1, 'accept', peer=caller)[0], 200)
        self.assertEqual(self.action(2, 'profile', company='Başka Firma', first_name='Ada', last_name='Soyad')[0], 200)
        call = self.action(0, 'call_start', peer=callee)[1]['id']
        candidate = {'candidate': 'candidate:1 1 udp 1 127.0.0.1 9 typ host', 'sdpMid': '0', 'sdpMLineIndex': 0}
        self.assertEqual(self.action(0, 'call_candidates', id=call, candidates=[candidate, candidate])[0], 200)
        self.assertEqual(self.api(1, view='calls', call=call)[1]['call']['candidates'], [candidate])
        self.assertEqual(self.api(0, view='calls', call=call)[1]['call']['candidates'], [])
        self.assertEqual(self.api(2, view='calls', call=call)[0], 404)
        self.assertEqual(self.action(2, 'call_candidates', id=call, candidates=[candidate])[0], 404)
        self.assertEqual(self.action(0, 'call_decline', id=call)[0], 409)
        self.assertEqual(self.action(1, 'call_decline', id=call)[0], 200)
        self.assertEqual(self.action(0, 'call_candidates', id=call, candidates=[candidate])[0], 409)

    def test_self_chat_is_private_and_included_in_owner_backup(self):
        member = self.profile(0)['id']
        self.assertEqual(self.action(0, 'send', peer=member, message='Kendime not')[0], 200)
        self.assertEqual(self.api(0, view='messages', peer=member)[1]['messages'][0]['body'], 'Kendime not')
        self.assertEqual(self.api(0, view='messages')[0], 404)
        self.assertEqual(self.api(1, view='messages', peer=member)[0], 403)
        self.assertEqual(self.api(1, view='notices')[1]['entries'], [])
        self.assertEqual(self.action(0, 'backup_create')[1]['count'], 1)
        self.assertEqual(self.action(1, 'backup_create')[1]['count'], 0)

    def test_company_owner_badge_is_admin_only_and_removed_on_company_change(self):
        member = self.profile(1)['id']
        self.assertEqual(self.action(1, 'company_owner', peer=member, enabled=True)[0], 403)
        self.assertEqual(self.action(0, 'company_owner', peer=member, enabled=True)[0], 200)
        self.assertTrue(self.api(0, view='public_profile', peer=member)[1]['profile']['company_owner'])
        self.assertEqual(self.api(1, view='notices')[1]['entries'][0]['kind'], 'company_owner')
        self.assertEqual(self.action(1, 'profile', company='Yeni Firma', first_name='Deniz', last_name='Test')[0], 200)
        self.assertNotIn('company_owner', self.api(0, view='public_profile', peer=member)[1]['profile'])

    def test_admin_can_edit_profile_names_without_exposing_surname_to_other_members(self):
        member = self.profile(1)['id']
        fields = dict(peer=member, company='Yeni Firma', first_name='Deniz', last_name='Yılmaz')
        self.assertEqual(self.action(1, 'admin_edit_profile', **fields)[0], 403)
        before = self.api(0, view='public_profile', peer=member)[1]
        self.assertEqual(before['editable_profile']['last_name'], 'GizliSoyad1')
        self.assertEqual(before['admin_email'], self.users[1])
        self.assertNotIn('email', before['profile'])
        self.assertNotIn('last_name', before['profile'])
        self.assertEqual(self.action(0, 'admin_edit_profile', **{**fields, 'last_name': ''})[0], 400)
        self.assertEqual(self.action(0, 'admin_edit_profile', **fields)[0], 200)
        updated = self.profile(1)
        self.assertEqual((updated['id'], updated['company'], updated['first_name'], updated['last_name']),
                         (member, 'YENİ FİRMA', 'Deniz', 'Yılmaz'))
        self.assertEqual(self.action(2, 'profile', company='Ada Cam', first_name='Arda', last_name='Test')[0], 200)
        visible = self.api(2, view='public_profile', peer=member)[1]
        self.assertEqual(visible['profile']['first_name'], 'Deniz')
        self.assertNotIn('editable_profile', visible)
        self.assertNotIn('admin_email', visible)
        self.assertNotIn('email', visible['profile'])
        self.assertNotIn('last_name', visible['profile'])
        directory = self.api(2, view='people', q='Deniz')[1]['directory']
        self.assertEqual([person['id'] for person in directory], [member])

    def test_trade_role_is_admin_managed_and_visible_on_message_authors(self):
        group = self.group()
        member = self.profile(1)['id']
        self.assertEqual(self.action(1, 'trade_role', peer=member, role='Usta')[0], 403)
        self.assertEqual(self.action(0, 'trade_role', peer=member, role='Yönetici')[0], 400)
        self.assertEqual(self.action(0, 'trade_role', peer=member, role='Usta')[0], 200)
        self.assertEqual(self.action(1, 'send', peer=group, message='İmalat tamamlandı')[0], 200)
        self.assertEqual(self.api(0, view='messages', peer=group)[1]['messages'][0]['author']['trade_role'], 'Usta')
        self.assertEqual(self.action(0, 'trade_role', peer=member, role='Firma Ortağı')[0], 200)
        self.assertEqual(self.profile(1)['trade_role'], 'Firma Ortağı')
        self.assertEqual(self.action(0, 'trade_role', peer=member, role='Muhasebeci')[0], 200)
        self.assertEqual(self.profile(1)['trade_role'], 'Muhasebeci')
        self.assertEqual(self.action(0, 'trade_role', peer=member, role='')[0], 200)
        self.assertNotIn('trade_role', self.profile(1))
        self.assertEqual(self.action(0, 'trade_role', peer=member, role='Kalfa')[0], 200)
        self.assertEqual(self.action(1, 'profile', company='Yeni Firma', first_name='Deniz', last_name='Test')[0], 200)
        self.assertNotIn('trade_role', self.profile(1))

    def test_group_reply_emits_one_notification_for_the_original_author(self):
        group = self.group()
        self.assertEqual(self.action(0, 'send', peer=group, message='Cam ölçüsü')[0], 200)
        original = self.api(1, view='messages', peer=group)[1]['messages'][0]['id']
        self.assertEqual(self.action(1, 'send', peer=group, message='Ölçüyü aldım', reply_to=original)[0], 200)
        notices = self.api(0, view='notices')[1]['entries']
        self.assertEqual([item['kind'] for item in notices], ['reply'])

    @unittest.skipUnless(shutil.which('ffmpeg'), 'ffmpeg is installed in the deployed containers')
    def test_m4a_with_index_after_audio_can_be_uploaded(self):
        group = self.group()
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / 'phone.m4a'
            subprocess.run(['ffmpeg', '-nostdin', '-loglevel', 'error', '-f', 'lavfi',
                            '-i', 'sine=frequency=440:duration=15', '-c:a', 'aac', '-b:a', '96k', str(path)], check=True)
            data = path.read_bytes()
            self.assertLess(data.find(b'mdat'), data.find(b'moov'))
        with patch.object(self.app, 'chat_media_verdict', return_value='allowed'):
            attachment = self.attachment(data, 'audio/mp4', 'phone.m4a')
            self.assertEqual(self.action(0, 'send', peer=group, attachment=attachment, review=True)[0], 200)
        message = self.api(1, view='messages', peer=group)[1]['messages'][0]
        self.assertEqual(message['attachment']['kind'], 'audio')

    def test_push_registration_is_bound_to_the_signed_in_device(self):
        device_token = 'registered-device-token:' + 'a' * 60
        action = {'action': 'push_token', 'token': device_token}
        self.assertEqual(self.http('/api/chat', 1, action, account=self.users[0])[0], 403)
        self.assertEqual(self.http('/api/chat', 1, action, account=self.users[1])[0], 200)
        profile = self.profile(1)
        with self.app.db() as db:
            registration = db.execute('SELECT device,profile FROM chat_push_devices WHERE token=?',
                                      (device_token,)).fetchone()
            self.assertEqual((registration['device'], registration['profile']),
                             (server.digest('1' * 43), profile['id']))


    def test_daily_and_manual_backups_restore_only_visible_missing_messages(self):
        first, second = (self.profile(user)['id'] for user in (0, 1))
        self.assertEqual(self.action(2, 'profile', company='Diğer Firma', first_name='Ada', last_name='Aydın')[0], 200)
        group = self.group(members=(1, 2))
        self.assertEqual(self.action(0, 'request', peer=second)[0], 200)
        self.assertEqual(self.action(1, 'accept', peer=first)[0], 200)
        attachment = self.attachment(b'Kesim 1200 mm', 'text/plain', 'liste.txt')
        self.assertEqual(self.action(0, 'send', peer=second, attachment=attachment,
                                     message='Firma icin', link='https://example.com/katalog')[0], 200)
        self.assertEqual(self.action(1, 'send', peer=group, message='Genel bilgi')[0], 200)
        general = self.api(2, view='messages', peer=group)[1]['messages'][0]['id']
        private = self.api(1, view='messages', peer=first)[1]['messages'][0]['id']
        beginning = datetime(2026, 12, 8, 2, 59, tzinfo=chat_backup.ZONE)
        chat_backup.daily(self.app, beginning)
        self.assertIsNone(self.api(1, view='backup')[1]['daily'])
        due = beginning.replace(hour=3, minute=17)
        chat_backup.daily(self.app, due)
        chat_backup.daily(self.app, due.replace(minute=25))
        self.assertEqual(self.api(1, view='backup')[1]['daily'], int(due.timestamp()))
        self.assertEqual(self.api(2, view='backup')[1]['count'], 1)
        self.assertEqual(self.action(1, 'backup_create')[1]['count'], 2)
        with self.app.db() as db:
            db.execute('DELETE FROM chat_messages WHERE id IN (?,?)', (private, general))
        self.assertEqual(self.action(2, 'backup_restore')[1]['restored'], 1)
        self.assertEqual(self.http('/chat/attachment/' + private, 2)[0], 404)
        self.assertEqual(self.action(1, 'backup_restore')[1]['restored'], 1)
        self.assertEqual(self.action(1, 'backup_restore')[1]['restored'], 0)
        self.assertEqual(self.api(0, view='messages', peer=second)[1]['messages'][0]['link'],
                         'https://example.com/katalog')
        self.assertEqual(self.http('/chat/attachment/' + private, 1), (200, b'Kesim 1200 mm'))

    def test_retracted_and_removed_content_is_scrubbed_from_backup(self):
        group = self.group()
        attachment = self.attachment(b'Kesim 1400 mm', 'text/plain', 'liste.txt')
        self.assertEqual(self.action(0, 'send', peer=group, message='Geri alinacak', attachment=attachment,
                                     link='https://example.com/olcu')[0], 200)
        self.assertEqual(self.action(1, 'send', peer=group, message='Ek kaldirilsin', attachment=attachment)[0], 200)
        messages = {message['body']: message['id'] for message in self.api(0, view='messages', peer=group)[1]['messages']}
        first, second = messages['Geri alinacak'], messages['Ek kaldirilsin']
        self.assertEqual(self.action(0, 'backup_create')[0], 200)
        self.assertEqual(self.action(0, 'retract', message_id=first)[0], 200)
        self.assertEqual(self.action(1, 'remove_attachment', message_id=second)[0], 200)
        with self.app.db() as db:
            db.execute('DELETE FROM chat_messages WHERE id IN (?,?)', (first, second))
        self.assertEqual(self.action(0, 'backup_restore')[1]['restored'], 2)
        messages = {message['id']: message for message in self.api(0, view='messages', peer=group)[1]['messages']}
        self.assertTrue(messages[first]['retracted'])
        self.assertEqual(messages[first]['body'], '')
        self.assertNotIn('link', messages[first])
        self.assertNotIn('attachment', messages[second])

    def test_directory_allows_requests_to_old_and_offline_accounts(self):
        with self.app.db(serialize=True) as db:
            db.execute('DELETE FROM member_sessions WHERE email=?', (self.users[1],))
            db.execute('INSERT INTO accounts VALUES(?,?,?,?,NULL)', ('eski@gmail.com', b'salt', b'hash', 1))
            company_chat.backfill_directory(db)
            legacy_id = company_chat.current(db, 'eski@gmail.com')['id']
            company_chat.backfill_directory(db)
            self.assertEqual(company_chat.current(db, 'eski@gmail.com')['id'], legacy_id)
        people = self.api(0, view='people')[1]['directory']
        self.assertTrue(next(person for person in people if person['first_name'] == 'Test1')['chat_available'])
        legacy = next(person for person in people if person['id'] == legacy_id)
        self.assertFalse(legacy['chat_available'])
        self.assertNotIn('eski@gmail.com', json.dumps(legacy))
        self.assertEqual(self.action(0, 'request', peer=legacy_id)[0], 200)
        self.assertEqual(self.api(0, view='messages', peer=legacy_id)[0], 404)
        self.assertNotIn(legacy_id, [person['id'] for person in self.api(0, view='people', mentions='1')[1]['directory']])
        pending = next(person for person in people if person['id'] != legacy_id and not person['chat_available'])
        self.assertEqual(self.action(0, 'request', peer=pending['id'])[0], 200)
        self.assertEqual(self.action(2, 'profile', company='Yeni Bayi', first_name='Arda', last_name='Soyad')[0], 200)
        self.assertEqual(self.profile(2)['id'], pending['id'])
        self.assertEqual(self.api(2, view='people')[1]['friends'][0]['status'], 'received')

    def test_directory_pages_reach_every_registered_profile(self):
        with self.app.db(serialize=True) as db:
            for index in range(101):
                email = f'bayi{index}@gmail.com'
                db.execute('INSERT INTO accounts VALUES(?,?,?,?,NULL)', (email, b'salt', b'hash', 1))
                db.execute('INSERT INTO approvals VALUES(?,?)', (email, 1))
                company_chat.save_profile(db, email, (f'Bayi {index:03}', 'Deniz', 'Soyad'))
        results, offset = [], 0
        while offset is not None:
            result = self.api(0, view='people', q='bayi', offset=offset)[1]
            results.extend(profile['id'] for profile in result['directory'])
            offset = result['next_offset']
        self.assertEqual(len(results), 101)
        self.assertEqual(len(set(results)), 101)
