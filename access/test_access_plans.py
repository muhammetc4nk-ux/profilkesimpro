import base64
import hashlib
import http.client
import io
import json
import os
import re
import tempfile
import threading
import unittest
from concurrent.futures import ThreadPoolExecutor
from email import policy
from email.parser import BytesParser
from contextlib import contextmanager
from pathlib import Path
from unittest.mock import patch
from urllib.parse import parse_qs, urlencode

import server


class AccessPlanTest(unittest.TestCase):
    owner = 'owner@gmail.com'
    member = 'member@gmail.com'
    password = 'test-password-123'
    origin = 'https://profilx.test'
    devices = ('a' * 43, 'b' * 43, 'c' * 43)

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.path = Path(folder.name) / 'access.sqlite3'
        self.now = 0
        for replacement in (patch.object(server, 'timestamp', lambda: self.now),
                            patch.object(server, 'digest_password', lambda value, salt:
                                hashlib.sha256(salt + value.encode()).digest())):
            replacement.start()
            self.addCleanup(replacement.stop)
        self.app = server.Access(self.path, self.origin, self.owner)
        with self.app.db() as db:
            for email in (self.owner, self.member):
                salt = email.encode()
                db.execute('INSERT INTO accounts VALUES (?,?,?,?,NULL)',
                           (email,salt,server.digest_password(self.password,salt),1))

    def login(self, device, email=None):
        return self.app.login(email or self.member, self.password, device)

    def test_window_expiry_limits_and_reset(self):
        start, end, limit = server.access_window('2026-12-03','2026-12-03','2')
        self.assertEqual(end - start, 86400)
        self.assertEqual(start, 1796245200)
        self.now = start - 1
        self.app.change_access(self.member, 'approve', (start,end,limit))
        self.assertIn('başlayacak', self.login(self.devices[0])[1])
        self.now = start
        first, second = [self.login(device)[0] for device in self.devices[:2]]
        self.assertIsNotNone(first)
        self.assertIsNotNone(second)
        self.assertIn('Cihaz sınırına', self.login(self.devices[2])[1])
        self.assertEqual(self.app.session_details(first,self.devices[0]), (self.member,False,86400))
        self.assertEqual(self.app.session(first,self.devices[1]), (None,False))
        self.app.change_access(self.member, 'approve', (start,end,1))
        self.assertIsNone(self.app.session(second,self.devices[1])[0])
        self.assertEqual(self.app.session(first,self.devices[0])[0],self.member)
        self.app.change_access(self.member, 'reset')
        self.assertIsNone(self.app.session(first,self.devices[0])[0])
        third, _ = self.login(self.devices[2])
        self.assertIsNotNone(third)
        self.now = end - 1
        self.assertEqual(self.app.session_details(third,self.devices[2])[2],1)
        self.now = end
        self.assertIsNone(self.app.session(third,self.devices[2])[0])
        self.assertIn('süren doldu', self.login(self.devices[2])[1])
        self.assertIsNotNone(self.login(self.devices[0], self.owner)[0])
        self.assertIsNotNone(self.login(self.devices[1], self.owner)[0])

    def test_concurrent_logins_share_limit(self):
        self.now = 100
        self.app.change_access(self.member, 'approve', (1,1000,1))
        with ThreadPoolExecutor(max_workers=3) as pool:
            tokens = list(pool.map(self.login,self.devices))
        self.assertEqual(sum(token is not None for token, _ in tokens),1)

    def test_migration_preserves_legacy_device_and_session(self):
        self.app.change_access(self.member, 'approve')
        device, token = self.devices[0], 's' * 43
        with self.app.db() as db:
            db.execute('UPDATE accounts SET device=? WHERE email=?', (server.digest(device),self.member))
            db.execute('INSERT INTO sessions VALUES (?,?,?,?)',
                       (server.digest(token),self.member,server.digest(device),server.SESSION_SECONDS))
        self.app = server.Access(self.path,self.origin,self.owner)
        self.assertEqual(self.app.session(token,device)[0],self.member)
        self.assertIn('Cihaz sınırına',self.login(self.devices[1])[1])
        self.app.change_access(self.member,'reset')
        self.app = server.Access(self.path,self.origin,self.owner)
        self.assertIsNone(self.app.session(token,device)[0])
        self.assertIsNotNone(self.login(self.devices[1])[0])

    @contextmanager
    def http(self):
        with server.build_server(self.app,port=0) as service:
            thread = threading.Thread(target=service.serve_forever)
            thread.start()
            try:
                yield service.server_address[1]
            finally:
                service.shutdown()
                thread.join()

    def test_registration_requires_current_notice_and_keeps_receipt(self):
        mail = {}
        notifications = []

        def notice_mailer(recipient, subject, body):
            notifications.append((recipient, subject, body))
            if len(notifications) == 1:
                raise OSError('temporary email transport failure')

        settings = {
            'PROFILX_KVKK_CONTROLLER': 'ProfilX Test & Co',
            'PROFILX_KVKK_CONTACT': 'Test application address',
            'PROFILX_KVKK_TRANSFERS': 'No external transfer in this test.',
        }
        with patch.dict(os.environ, settings):
            self.app = server.Access(self.path, self.origin, self.owner, mailer=mail.__setitem__,
                                     notice_mailer=notice_mailer)
        revision = self.app.registration_revision
        data = {'email': 'new@gmail.com', 'password': self.password,
                'password_repeat': self.password, 'app': 'android'}
        with self.http() as port:
            def request(method, path, form=None, cookie=''):
                headers = {'Origin': self.origin, 'Content-Type': 'application/x-www-form-urlencoded', 'Cookie': cookie}
                conn = http.client.HTTPConnection('127.0.0.1', port, timeout=3)
                try:
                    conn.request(method, path, urlencode(form) if form is not None else None, headers)
                    response = conn.getresponse()
                    return response.status, response.getheader('Set-Cookie'), response.read().decode()
                finally:
                    conn.close()

            status, _, page = request('GET', '/register?app=android')
            self.assertEqual(status, 200)
            self.assertIn(f'name="privacy_ack" value="{revision}" required', page)
            self.assertIn('ProfilX Test &amp; Co', page)
            self.assertIn('name="password_repeat"', page)
            self.assertIn('aria-controls="auth-password"', page)
            self.assertIn('aria-controls="auth-password-repeat"', page)
            self.assertIn('<dialog class="registration-dialog"', page)

            for repeat in ('', self.password + ' '):
                status, cookie, page = request('POST', '/register',
                                               {**data, 'password_repeat': repeat, 'privacy_ack': revision})
                self.assertEqual(status, 400)
                self.assertIsNone(cookie)
                self.assertIn(server.REGISTRATION_PASSWORD_MISMATCH, page)
                self.assertNotIn(self.password, page)
            for submitted in (data, {**data, 'privacy_ack': 'old-revision'}):
                status, cookie, page = request('POST', '/register', submitted)
                self.assertEqual(status, 400)
                self.assertIsNone(cookie)
                self.assertIn(server.REGISTRATION_NOTICE_REQUIRED, page)
            self.assertFalse(mail)
            with self.app.db() as db:
                self.assertEqual(db.execute('SELECT count(*) FROM challenges').fetchone()[0], 0)
                self.assertEqual(db.execute('SELECT count(*) FROM limits').fetchone()[0], 0)

            self.now = 100
            status, cookie, _ = request('POST', '/register', {**data, 'privacy_ack': revision})
            self.assertEqual(status, 200)
            self.assertTrue(cookie.startswith('__Host-px-verify='))
            self.now = 110
            verify_cookie = cookie.split(';', 1)[0]
            self.assertFalse(self.app.deliver_notice_email())
            wrong_code = f"{(int(mail[data['email']]) + 1) % 10**8:08d}"
            _, _, page = request('POST', '/verify', {'code': wrong_code, 'app': 'android'}, verify_cookie)
            self.assertIn('Kod hatalı', page)
            self.assertFalse(self.app.deliver_notice_email())

            verified = {'code': mail[data['email']], 'app': 'android'}
            status, _, page = request('POST', '/verify', verified, verify_cookie)
            self.assertEqual(status, 200)
            self.assertIn('Gmail doğrulandı', page)
            _, _, page = request('POST', '/verify', verified, verify_cookie)
            self.assertIn('Kod hatalı', page)

        self.assertFalse(notifications)
        with self.assertLogs(level='WARNING'):
            self.assertTrue(self.app.deliver_notice_email())
        self.assertFalse(self.app.deliver_notice_email())
        self.now += server.NOTICE_EMAIL_RETRY_SECONDS
        with ThreadPoolExecutor(max_workers=2) as pool:
            outcomes = list(pool.map(lambda _: self.app.deliver_notice_email(), range(2)))
        self.assertCountEqual(outcomes, [True, False])
        self.assertEqual(notifications, [
            (self.owner, 'ProfilX KVKK bildirim e-postası',
             'new@gmail.com KVKK Aydınlatma Metni’ni okuduğunu onayladı.')
        ] * 2)
        self.assertFalse(self.app.deliver_notice_email())

        with self.app.db() as db:
            receipt = db.execute('SELECT revision, acknowledged FROM account_notice_acknowledgements WHERE email=?',
                                 (data['email'],)).fetchone()
            self.assertEqual(tuple(receipt), (revision, 100))
            self.assertEqual(db.execute('SELECT count(*) FROM challenge_notice_acknowledgements').fetchone()[0], 0)
            saved = db.execute('SELECT body FROM registration_notices WHERE revision=?', (revision,)).fetchone()
            self.assertEqual(saved['body'], self.app.registration_notice)

    def test_incomplete_notice_disables_registration_and_preserves_existing_login(self):
        with patch.dict(os.environ, {'PROFILX_KVKK_CONTROLLER': 'ProfilX Test',
                                     'PROFILX_KVKK_CONTACT': '', 'PROFILX_KVKK_TRANSFERS': ''}):
            self.app = server.Access(self.path, self.origin, self.owner)
        self.assertEqual(self.app.register('new@gmail.com', self.password), (None, server.REGISTRATION_UNAVAILABLE))
        self.assertIsNotNone(self.login(self.devices[0], self.owner)[0])
        with self.http() as port:
            conn = http.client.HTTPConnection('127.0.0.1', port, timeout=3)
            try:
                conn.request('GET', '/register')
                result = conn.getresponse()
                self.assertEqual(result.status, 503)
                self.assertNotIn('name="email"', result.read().decode())
            finally:
                conn.close()

    def test_privacy_request_verifies_email_encrypts_details_and_limits_access(self):
        from cryptography.fernet import Fernet

        mail = {}
        settings = {
            'PROFILX_KVKK_CONTROLLER': 'ProfilX Test',
            'PROFILX_KVKK_CONTACT': '',
            'PROFILX_KVKK_TRANSFERS': 'No external transfer in this test.',
            'PROFILX_KVKK_REQUEST_KEY': Fernet.generate_key().decode(),
        }
        with patch.dict(os.environ, settings):
            self.app = server.Access(self.path, self.origin, self.owner, mailer=mail.__setitem__)
        self.now = 100
        owner_token, _ = self.login(self.devices[0], self.owner)
        owner = f'__Host-px-session={owner_token}; __Host-px-device={self.devices[0]}'
        email = 'privacy-test@example.test'
        data = {'step': 'details', 'name': '<test name>', 'citizenship': 'tr', 'identity': '12345678901',
                'address': 'Synthetic address', 'request': 'Synthetic request'}
        with self.http() as port:
            def request(method, path, form=None, cookie=''):
                headers = {'Origin': self.origin, 'Content-Type': 'application/x-www-form-urlencoded', 'Cookie': cookie}
                conn = http.client.HTTPConnection('127.0.0.1', port, timeout=3)
                try:
                    conn.request(method, path, urlencode(form) if form else None, headers)
                    result = conn.getresponse()
                    return result.status, result.getheader('Set-Cookie'), result.read().decode()
                finally:
                    conn.close()

            route = '/kvkk/basvuru'
            self.assertIn(route, request('GET', '/register')[2])
            self.assertIn('E-posta adresi', request('GET', route)[2])
            self.assertEqual(request('POST', route, data)[0], 403)
            self.assertEqual(request('GET', '/admin/kvkk')[0], 403)

            status, cookie, _ = request('POST', route, {'step': 'email', 'email': email})
            self.assertEqual(status, 200)
            cookie = cookie.split(';', 1)[0]
            self.assertEqual(request('POST', route, data, cookie)[0], 403)
            wrong = '00000000' if mail[email] != '00000000' else '11111111'
            self.assertEqual(request('POST', route, {'step': 'code', 'code': wrong}, cookie)[0], 400)
            self.assertIn('Tebligat adresi', request('POST', route, {'step': 'code', 'code': mail[email]}, cookie)[2])
            self.assertEqual(request('POST', route, {**data, 'identity': '123'}, cookie)[0], 400)
            status, _, page = request('POST', route, data, cookie)
            self.assertEqual(status, 201)
            reference = re.search(r'Başvuru numarası <strong>([0-9a-f]{24})', page)[1]
            self.assertNotIn(data['identity'], page)
            self.assertEqual(request('POST', route, data, cookie)[0], 403)
            admin_path = '/admin/kvkk?ref=' + reference
            self.assertEqual(request('GET', admin_path)[0], 403)
            self.assertIn('&lt;test name&gt;', request('GET', admin_path, cookie=owner)[2])
            self.assertEqual(request('POST', '/admin/kvkk', {'reference': reference})[0], 403)
            self.now = 120
            self.assertEqual(request('POST', '/admin/kvkk', {'reference': reference}, owner)[0], 303)
            self.assertIn('Yanıtlandı', request('GET', '/admin/kvkk', cookie=owner)[2])

        with self.app.db() as db:
            row = db.execute('SELECT * FROM privacy_requests').fetchone()
            self.assertEqual(row['answered'], 120)
            self.assertNotIn(data['identity'].encode(), row['payload'])
            self.assertNotIn(email.encode(), row['payload'])
            self.assertEqual(db.execute('SELECT count(*) FROM privacy_request_sessions').fetchone()[0], 0)

    def test_gmail_dispatch_exchanges_refresh_token_and_sends_message(self):
        settings = {'PROFILX_EMAIL_PROVIDER': 'gmail',
                    'PROFILX_GMAIL_CLIENT_ID': 'test-client',
                    'PROFILX_GMAIL_CLIENT_SECRET': 'test-secret',
                    'PROFILX_GMAIL_REFRESH_TOKEN': 'test-refresh',
                    'PROFILX_GMAIL_FROM': self.owner}
        with patch.dict(os.environ, settings, clear=True), patch.object(server, 'urlopen') as transport:
            token_response = io.BytesIO(b'{"access_token":"test-access"}')
            send_response = io.BytesIO()
            send_response.status = 200
            transport.side_effect = [token_response, send_response]
            server.send_email(self.member, 'KVKK bildirimi', 'ProfilX deneme bildirimi.')
            token_request, send_request = (call.args[0] for call in transport.call_args_list)
            self.assertEqual(token_request.full_url, 'https://oauth2.googleapis.com/token')
            self.assertEqual(parse_qs(token_request.data.decode()), {
                'grant_type': ['refresh_token'], 'client_id': ['test-client'],
                'client_secret': ['test-secret'], 'refresh_token': ['test-refresh']
            })
            self.assertEqual(send_request.full_url, 'https://gmail.googleapis.com/gmail/v1/users/me/messages/send')
            self.assertEqual(send_request.get_header('Authorization'), 'Bearer test-access')
            raw = base64.urlsafe_b64decode(json.loads(send_request.data)['raw'])
            message = BytesParser(policy=policy.default).parsebytes(raw)
            self.assertEqual(message['From'], self.owner)
            self.assertEqual(message['To'], self.member)
            self.assertEqual(message['Subject'], 'KVKK bildirimi')
            self.assertEqual(message.get_content().strip(), 'ProfilX deneme bildirimi.')
            self.assertNotIn(b'test-secret', raw)

            transport.reset_mock()
            del os.environ['PROFILX_GMAIL_REFRESH_TOKEN']
            with self.assertRaises(ValueError):
                server.send_code(self.member, '12345678')
            transport.assert_not_called()

    def test_sendix_dispatch_preserves_brevo_default_and_avoids_fallback(self):
        settings = {'PROFILX_EMAIL_PROVIDER': 'sendix',
                    'PROFILX_SENDIX_API_KEY': 'test-sendix-key',
                    'PROFILX_SENDIX_FROM': 'bildirim@example.test',
                    'PROFILX_BREVO_API_KEY': 'test-brevo-key',
                    'PROFILX_BREVO_FROM': 'brevo@example.test'}
        with patch.dict(os.environ, settings, clear=True), patch.object(server, 'urlopen') as transport:
            transport.return_value.__enter__.return_value.status = 201
            server.send_code(self.member, '12345678')
            sent, = transport.call_args.args
            self.assertEqual(sent.full_url, 'https://sendix.dev/api/v1/emails')
            self.assertEqual(sent.get_header('Authorization'), 'Bearer test-sendix-key')
            self.assertEqual(json.loads(sent.data), {
                'from': 'bildirim@example.test', 'to': [self.member],
                'subject': 'ProfilX doğrulama kodu',
                'text': 'ProfilX doğrulama kodun: 12345678\nBu kod 15 dakika geçerlidir.'
            })

            transport.reset_mock()
            del os.environ['PROFILX_SENDIX_API_KEY']
            with self.assertRaises(ValueError):
                server.send_email(self.owner, 'KVKK bildirimi', 'Test bildirimi')
            transport.assert_not_called()

            del os.environ['PROFILX_EMAIL_PROVIDER']
            server.send_email(self.owner, 'KVKK bildirimi', 'Test bildirimi')
            sent, = transport.call_args.args
            self.assertEqual(sent.full_url, 'https://api.brevo.com/v3/smtp/email')
            self.assertEqual(sent.get_header('Api-key'), 'test-brevo-key')

    def test_admin_http_authorization_validation_and_renewal(self):
        start, end, _ = server.access_window('2026-12-03','2026-12-03','1')
        self.now = start
        self.app.change_access(self.member,'approve',(start,end,1))
        owner_token, _ = self.login(self.devices[0],self.owner)
        member_token, _ = self.login(self.devices[1])
        owner = f'__Host-px-session={owner_token}; __Host-px-device={self.devices[0]}'
        member = f'__Host-px-session={member_token}; __Host-px-device={self.devices[1]}'
        plan = {'email':self.member,'action':'approve','starts':'2026-12-03','ends':'2026-12-04','device_limit':'2'}
        with self.app.db() as db:
            salt = b'pending'
            db.execute('INSERT INTO accounts VALUES (?,?,?,?,NULL)',
                       ('pending@gmail.com',salt,server.digest_password(self.password,salt),self.now))
        with self.http() as port:
            def request(method, path, cookie, form=None):
                headers = {'Cookie':cookie, 'Origin':self.origin, 'Content-Type':'application/x-www-form-urlencoded'}
                with self.subTest(method=method,path=path):
                    conn = http.client.HTTPConnection('127.0.0.1',port,timeout=3)
                    try:
                        conn.request(method,path,urlencode(form) if form else None,headers)
                        result = conn.getresponse()
                        return result.status,dict(result.getheaders()),result.read().decode()
                    finally:
                        conn.close()
            self.assertEqual(request('POST','/admin',member,plan)[0],403)
            status, _, page = request('POST','/admin',owner,{**plan,'device_limit':'0'})
            self.assertEqual(status,200)
            self.assertIn('Cihaz sınırı 1–100',page)
            self.assertEqual(request('POST','/admin',owner,plan)[0],303)
            status, _, page = request('GET','/admin',owner)
            self.assertEqual(status,200)
            self.assertIn('1/2 bağlı cihaz',page)
            self.assertIn('2 gün',page)
            self.assertIn('pending@gmail.com',page)
            self.assertIn('Yetki bekleniyor',page)
            self.assertIn('7 gün içinde erişimi bitecek hesaplar',page)
            self.now = end
            status, headers, _ = request('GET','/session/android',member)
            self.assertEqual(status,204)
            self.assertEqual(headers['X-ProfilX-Access-Seconds'],'86400')
            self.now += 86400
            self.assertEqual(request('GET','/session/android',member)[0],401)
            self.assertEqual(request('GET','/api/cut-vision',member)[0],401)

    def test_presence_counts_accounts_once_and_expires_idle_accounts(self):
        self.app.change_access(self.member, 'approve', (0,1000,2))
        accounts = (self.member, self.member, self.owner)
        cookies = []
        for device, email in zip(self.devices, accounts):
            token, _ = self.login(device,email)
            cookies.append(f'__Host-px-session={token}; __Host-px-device={device}')
        with self.http() as port:
            def presence(cookie):
                conn = http.client.HTTPConnection('127.0.0.1',port,timeout=3)
                try:
                    conn.request('GET','/session/android',
                                 headers={'Cookie':cookie,'X-ProfilX-Presence':'1'})
                    response = conn.getresponse()
                    return response.status, response.getheader('X-ProfilX-Active-Count')
                finally:
                    conn.close()
            self.assertEqual(presence(''),(401,None))
            self.assertEqual(presence(cookies[0]),(204,'1'))
            self.assertEqual(presence(cookies[1]),(204,'1'))
            self.assertEqual(presence(cookies[2]),(204,'2'))
            self.now = 89
            self.assertEqual(presence(cookies[2]),(204,'2'))
            self.now = 90
            self.assertEqual(presence(cookies[2]),(204,'1'))

    def test_workshop_trace_sync_requires_authentication_and_current_revision(self):
        self.app.change_access(self.member, 'approve')
        member_token, _ = self.login(self.devices[0])
        owner_token, _ = self.login(self.devices[1], self.owner)
        member = f'__Host-px-session={member_token}; __Host-px-device={self.devices[0]}'
        owner = f'__Host-px-session={owner_token}; __Host-px-device={self.devices[1]}'
        payload = json.dumps({'format': 1, 'positions': {}, 'files': [],
                              'productionTrace': {'example': {'action': 'Onay'}}}).encode()
        with self.http() as port:
            def request(method, cookie='', match='0'):
                headers={'Cookie':cookie,'Origin':self.origin,'Content-Type':'application/json','If-Match':match}
                conn=http.client.HTTPConnection('127.0.0.1',port,timeout=3)
                try:
                    conn.request(method,'/api/workshop-project',payload if method=='POST' else None,headers)
                    result=conn.getresponse()
                    return result.status,result.getheader('ETag'),result.read()
                finally:
                    conn.close()
            self.assertEqual(request('GET')[0],401)
            self.assertEqual(request('GET',member),(204,'"0"',b''))
            self.assertEqual(request('POST',member)[0:2],(204,'"1"'))
            self.assertEqual(request('POST',member)[0],409)
            self.assertEqual(request('GET',member),(200,'"1"',payload))
            self.assertEqual(request('GET',owner),(204,'"0"',b''))


if __name__ == '__main__':
    unittest.main()
