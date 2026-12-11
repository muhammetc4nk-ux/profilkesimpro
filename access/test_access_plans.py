import base64
import hashlib
import http.client
import json
import re
import tempfile
import threading
import unittest
from concurrent.futures import ThreadPoolExecutor
from contextlib import contextmanager
from pathlib import Path
from unittest.mock import patch
from urllib.parse import urlencode

import server


class AccessPlanTest(unittest.TestCase):
    owner = 'owner@gmail.com'
    member = 'member@gmail.com'
    password = 'Test-password-123'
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

    def test_registration_delete_invalidates_sessions_and_removes_account_data(self):
        self.app.change_access(self.member, 'approve')
        token = self.login(self.devices[0])[0]
        self.assertTrue(token)
        with self.app.db() as db:
            db.execute('INSERT INTO operation_history VALUES (?,?,?,?,?)',
                       (self.member, 'record', 1, 'save', b'{}'))
        self.app.change_access(self.member, 'delete_registration')
        self.assertIsNone(self.app.session(token, self.devices[0])[0])
        self.assertIsNone(self.login(self.devices[0])[0])
        with self.app.db() as db:
            for table in ('approvals', 'accounts', 'member_sessions', 'recent_accounts', 'operation_history'):
                self.assertIsNone(db.execute(f'SELECT 1 FROM {table} WHERE email=?', (self.member,)).fetchone(), table)
        self.assertRaises(ValueError, self.app.change_access, self.owner, 'delete_registration')

    def test_clear_history_leaves_tombstones_for_other_devices(self):
        request = object.__new__(server.Request)
        with self.app.db(serialize=True) as db:
            for email in (self.owner, self.member):
                for n in range(1, 4):
                    db.execute('INSERT INTO operation_history VALUES (?,?,?,?,?)',
                               (email, f'record{n}', n, 'save', b'{}'))
            request.clear_operation_history(db, self.member, 'clear')
            result = request.sync_history(db, self.member, 3, [])
            self.assertEqual([(entry['revision'], entry['entry']) for entry in result['entries']],
                             [(4, None), (5, None), (6, None)])
            self.assertEqual(len(request.sync_history(db, self.owner, 0, [])['entries']), 3)
            request.clear_operation_history(db, self.member, 'retry')
            self.assertEqual(request.sync_history(db, self.member, 6, [])['entries'], [])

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

    def test_customer_cards_follow_their_account_and_preserve_work_notes(self):
        self.app.history_available = True
        self.app.change_access(self.member, 'approve', (0, 1000, 2))
        def cookie(email, device):
            token, _ = self.login(device, email)
            return f'__Host-px-session={token}; __Host-px-device={device}'
        initial = dict(action='save', id='0716bc50-5634-40a4-a8dd-da5ce0b3788e', revision=0,
                       firstName='Çağrı', lastName='Işık', phone='(0532) 123 45 67',
                       address='Örnek Mahallesi', workNote='Ölçü al\nMontaja git')
        with self.http() as port:
            def request(data, auth='', account=None, origin=self.origin):
                headers = {'Origin': origin, 'Cookie': auth, 'Content-Type': 'application/json'}
                if account:
                    headers['X-ProfilX-Account'] = account
                connection = http.client.HTTPConnection('127.0.0.1', port, timeout=3)
                try:
                    connection.request('POST', '/api/customers', json.dumps(data), headers)
                    response = connection.getresponse()
                    body = response.read()
                    return response.status, json.loads(body) if body else None
                finally:
                    connection.close()

            owner = cookie(self.owner, self.devices[0])
            member = cookie(self.member, self.devices[1])
            self.assertEqual(request({'action': 'list'})[0], 401)
            self.assertEqual(request({'action': 'list'}, owner, self.member)[0], 403)
            self.assertEqual(request({'action': 'list'}, owner, origin='https://other.test')[0], 403)
            self.assertEqual(request({**initial, 'phone': '5321234567?text=x'}, owner)[0], 400)
            status, result = request(initial, owner)
            self.assertEqual(status, 200)
            saved = result['customer']
            self.assertEqual(saved['phone'], '+905321234567')
            self.assertEqual(saved['workNote'], initial['workNote'])
            self.assertEqual(saved['revision'], 1)
            details = {'action': 'get', 'id': initial['id']}
            self.assertEqual(request(details, owner), (200, result))
            self.assertEqual(request(details, member)[0], 404)
            self.assertEqual(request({**details, 'directory': 'glass-firms'}, owner)[0], 404)
            self.assertEqual(request({**details, 'id': 'bad'}, owner)[0], 400)
            self.assertEqual(request(initial, owner), (200, result))
            self.assertEqual(request({'action': 'list'}, member)[1]['customers'], [])
            self.assertEqual(request({**initial, 'revision': 1}, member)[0], 409)
            self.assertEqual(request({**initial, 'workNote': 'Eski kayıt'}, owner)[0], 409)
            status, changed = request({**initial, 'revision': 1, 'workNote': 'Montaj tamamlandı'}, owner)
            self.assertEqual(status, 200)
            self.assertEqual(changed['customer']['revision'], 2)
            new_session = cookie(self.owner, self.devices[2])
            for search in ('cagri isik', '05321234567'):
                self.assertEqual(request({'action': 'list', 'search': search}, new_session)[1]['customers'],
                                 [changed['customer']])
            self.assertEqual(request({'action': 'list', 'search': '%'}, owner)[1]['customers'], [])

            groups = ('glass-firms', 'zip-firms', 'screen-firms', 'dealers', 'suppliers')
            for index, group in enumerate(groups):
                company = dict(action='save', directory=group, id=f'aa3f3f71-a2fb-4b89-8432-{index:012d}',
                               revision=0, firstName='Örnek ' + group, phone='0850 111 22 33',
                               address='Ignored in company directories', workNote='Ignored')
                status, result = request(company, owner)
                self.assertEqual(status, 200)
                self.assertEqual(result['customer']['address'], '')
                self.assertEqual(result['customer']['workNote'], '')
                self.assertEqual(result['customer']['phone'], '+908501112233')
                self.assertEqual(request(dict(action='list', directory=group), member)[1]['customers'], [])
                self.assertEqual(request({**company, 'directory': 'customers'}, owner)[0], 409)
            member_cards = {}
            for index, group in enumerate(('customers', *groups)):
                card = dict(initial, directory=group, id=f'bb3f3f71-a2fb-4b89-8432-{index:012d}')
                status, member_card = request(card, member)
                self.assertEqual(status, 200)
                member_cards[group] = member_card['customer']
            self.app.change_access(self.member, 'revoke')
            self.assertEqual(request({'action': 'list'}, member)[0], 401)
            self.app.change_access(self.member, 'approve', (0, 1000, 1))
            self.assertEqual(request({'action': 'list'}, member)[0], 401)
            restored_member = cookie(self.member, self.devices[2])
            for group, card in member_cards.items():
                self.assertEqual(request(dict(action='list', directory=group), restored_member)[1]['customers'], [card])
            for group in groups:
                status, result = request(dict(action='list', directory=group), owner)
                self.assertEqual(status, 200)
                self.assertEqual([row['firstName'] for row in result['customers']], ['Örnek ' + group])
            self.assertEqual(request({'action': 'list'}, owner)[1]['customers'], [changed['customer']])
            self.assertEqual(request(dict(action='list', directory='invalid'), owner)[0], 400)

    def test_contact_directory_migration_keeps_existing_customer(self):
        with self.app.db() as db:
            db.execute('DROP INDEX customers_directory_order')
            db.execute('ALTER TABLE customers DROP COLUMN directory')
            db.execute('INSERT INTO customers VALUES (?,?,?,?,?,?,?,?,?,?)',
                       (self.owner, 'legacy', 3, 101, 'Özge', 'Çelik', '+905321234567',
                        'Adres', 'Kapı takılacak', 'ozge celik'))
        self.app = server.Access(self.path, self.origin, self.owner)
        with self.app.db() as db:
            row = db.execute('SELECT * FROM customers WHERE email=? AND directory=?', (self.owner, 'customers')).fetchone()
            self.assertEqual((row['id'], row['revision'], row['work_note']), ('legacy', 3, 'Kapı takılacak'))

    def test_registration_requires_matching_passwords_and_notice_before_email(self):
        sent = {}
        notices = []
        self.app.mailer = sent.__setitem__
        self.app.registration_notifier = lambda *notice: notices.append(notice)

        with self.http() as port:
            def request(method, path, data=None):
                headers = {'Origin': self.origin, 'Content-Type': 'application/x-www-form-urlencoded'}
                conn = http.client.HTTPConnection('127.0.0.1', port, timeout=3)
                try:
                    conn.request(method, path, urlencode(data) if data is not None else None, headers)
                    response = conn.getresponse()
                    return response.status, response.getheader('Set-Cookie'), response.read().decode()
                finally:
                    conn.close()

            for url in ('/register', '/register?app=android'):
                status, _, page = request('GET', url)
                self.assertEqual(status, 200)
                self.assertIn('name="password_repeat"', page)
                self.assertIn('data-password-toggle', page)
                self.assertIn('KVKK Aydınlatma Metni', page)
                self.assertIn(f'name="registration_notice" value="{server.REGISTRATION_NOTICE_VERSION}" required', page)
                self.assertNotIn('name="registration_notice" checked', page)

            form = {'email': 'new@gmail.com', 'password': self.password, 'app': 'android'}
            for submitted in (form, {**form, 'password_repeat': self.password + ' '}):
                _, cookie, page = request('POST', '/register', submitted)
                self.assertIsNone(cookie)
                self.assertIn('Şifreler eşleşmiyor', page)
                self.assertNotIn(self.password, page)
            self.assertFalse(sent)
            self.assertFalse(notices)

            matched = {**form, 'password_repeat': self.password,
                       'company': 'Cam Atölyesi', 'first_name': 'Ayşe', 'last_name': 'Kaya'}
            for submitted in (matched, {**matched, 'registration_notice': 'previous-version'}):
                _, cookie, page = request('POST', '/register', submitted)
                self.assertIsNone(cookie)
                self.assertIn('KVKK aydınlatma metnini oku ve kutuyu işaretle.', page)
            self.assertFalse(sent)
            self.assertFalse(notices)
            with self.app.db() as db:
                self.assertIsNone(db.execute('SELECT 1 FROM challenges').fetchone())

            _, cookie, page = request('POST', '/register', {
                **matched, 'registration_notice': server.REGISTRATION_NOTICE_VERSION,
            })
            self.assertTrue(cookie.startswith('__Host-px-verify='))
            self.assertIn('E-postanı doğrula', page)
            self.assertRegex(sent[form['email']], r'^[0-9]{8}$')
            self.assertEqual(notices, [(self.owner, form['email'], self.now)])

    def test_registration_notification_omits_code_and_does_not_replace_verification(self):
        with patch.object(server, 'send_mail') as mail:
            server.send_registration_notice(self.owner, 'new@gmail.com', self.now)
            to, subject, body = mail.call_args.args
            self.assertEqual(to, self.owner)
            self.assertIn('KVKK', subject)
            self.assertIn('new@gmail.com', body)
            self.assertIn(server.REGISTRATION_NOTICE_VERSION, body)
            self.assertNotIn(self.password, body)
        self.app.mailer = lambda email, code: None
        with patch.object(self.app, 'registration_notifier', side_effect=OSError), self.assertLogs(level='WARNING'):
            token, _ = self.app.register('new@gmail.com', self.password,
                                         notice_version=server.REGISTRATION_NOTICE_VERSION)
        self.assertIsNotNone(token)
        with patch.object(self.app, 'mailer', side_effect=OSError), patch.object(self.app, 'registration_notifier') as notice:
            token, _ = self.app.register('other@gmail.com', self.password,
                                         notice_version=server.REGISTRATION_NOTICE_VERSION)
            self.assertIsNone(token)
            notice.assert_not_called()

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

    def test_lifetime_access_from_admin_extends_active_session_and_can_be_revoked(self):
        self.now = 10
        self.app.change_access(self.member, 'approve', (0, 1000, 1))
        member_token, _ = self.login(self.devices[0])
        owner_token, _ = self.login(self.devices[1], self.owner)
        member = f'__Host-px-session={member_token}; __Host-px-device={self.devices[0]}'
        owner = f'__Host-px-session={owner_token}; __Host-px-device={self.devices[1]}'
        fields = {'email': self.member, 'action': 'approve_lifetime', 'device_limit': '1'}

        with self.http() as port:
            def request(method, path, cookie):
                headers = {'Cookie': cookie, 'Origin': self.origin, 'Content-Type': 'application/x-www-form-urlencoded'}
                conn = http.client.HTTPConnection('127.0.0.1', port, timeout=3)
                try:
                    conn.request(method, path, urlencode(fields) if method == 'POST' else None, headers)
                    response = conn.getresponse()
                    return response.status, response.read().decode()
                finally:
                    conn.close()

            self.assertIn('Süresiz erişim ver', request('GET', '/admin', owner)[1])
            self.assertEqual(request('POST', '/admin', member)[0], 403)
            fields['device_limit'] = '0'
            self.assertIn('Cihaz sınırı 1–100', request('POST', '/admin', owner)[1])
            fields['device_limit'] = '1'
            self.assertEqual(request('POST', '/admin', owner)[0], 303)
            self.assertIn('Süresiz erişim · 1 cihaz', request('GET', '/account', member)[1])
            self.assertNotIn('7 gün içinde erişimi bitecek hesaplar', request('GET', '/admin', owner)[1])
            self.now = 1001
            self.assertEqual(request('GET', '/session/android', member)[0], 204)
            self.assertIn('Cihaz sınırına', self.login(self.devices[2])[1])
            fields['action'] = 'revoke'
            status, confirmation = request('POST', '/admin', owner)
            self.assertEqual(status, 200)
            self.assertIn(self.member, confirmation)
            self.assertEqual(request('GET', '/session/android', member)[0], 204)
            fields['confirmation'] = re.search(r'name="confirmation" value="([^"]+)"', confirmation)[1]
            self.assertEqual(request('POST', '/admin', owner)[0], 303)
            self.assertEqual(request('GET', '/session/android', member)[0], 401)

    def test_admin_confirmation_is_bound_to_action_session_and_expires(self):
        self.now = 10
        self.app.change_access(self.member, 'approve')
        member, _ = self.login(self.devices[0])
        owner, _ = self.login(self.devices[1], self.owner)
        other_session, _ = self.login(self.devices[2], self.owner)

        with self.http() as port:
            def post(action, cookie=owner, **fields):
                device = self.devices[1] if cookie == owner else self.devices[2]
                headers = {'Cookie': f'__Host-px-session={cookie}; __Host-px-device={device}',
                           'Origin': self.origin, 'Content-Type': 'application/x-www-form-urlencoded'}
                conn = http.client.HTTPConnection('127.0.0.1', port, timeout=3)
                try:
                    data = urlencode({'email': self.member, 'action': action, 'app': 'android', **fields})
                    conn.request('POST', '/admin', data, headers)
                    result = conn.getresponse()
                    return result.status, result.read().decode()
                finally:
                    conn.close()

            def challenge(action, **fields):
                status, page = post(action, **fields)
                self.assertEqual(status, 200)
                self.assertIn(self.member, page)
                self.assertIn('Vazgeç', page)
                return re.search(r'name="confirmation" value="([^"]+)"', page)[1]

            token = challenge('reset')
            self.assertEqual(self.app.session(member, self.devices[0])[0], self.member)
            self.assertEqual(post('revoke', confirmation=token)[0], 200)
            self.assertEqual(post('reset', cookie=other_session, confirmation=token)[0], 200)
            self.assertEqual(self.app.session(member, self.devices[0])[0], self.member)
            self.assertEqual(post('reset', confirmation=token)[0], 303)
            self.assertIsNone(self.app.session(member, self.devices[0])[0])
            member, _ = self.login(self.devices[0])
            self.assertEqual(post('reset', confirmation=token)[0], 200)
            self.assertEqual(self.app.session(member, self.devices[0])[0], self.member)

            token = challenge('delete_registration', confirm_delete='yes')
            self.assertEqual(post('cancel_confirmation', confirmation=token)[0], 303)
            self.assertEqual(post('delete_registration', confirmation=token)[0], 200)
            self.assertEqual(self.app.session(member, self.devices[0])[0], self.member)
            token = challenge('revoke')
            self.now += server.ADMIN_CONFIRM_SECONDS
            self.assertEqual(post('revoke', confirmation=token)[0], 200)
            self.assertEqual(self.app.session(member, self.devices[0])[0], self.member)

    def test_access_plan_migration_preserves_timed_plans_and_accepts_lifetime_dates(self):
        self.app.change_access(self.member, 'approve', (0, 1000, 2))
        with self.app.db(serialize=True) as db:
            db.execute('ALTER TABLE access_plans RENAME TO access_plans_tmp')
            db.execute('''CREATE TABLE access_plans (
                          email TEXT PRIMARY KEY REFERENCES approvals(email) ON DELETE CASCADE,
                          starts BIGINT NOT NULL, ends BIGINT NOT NULL, device_limit INTEGER NOT NULL)''')
            db.execute('INSERT INTO access_plans SELECT email,starts,ends,device_limit FROM access_plans_tmp')
            db.execute('DROP TABLE access_plans_tmp')
        self.app = server.Access(self.path, self.origin, self.owner)
        with self.app.db() as db:
            self.assertEqual(tuple(server.grant_for(db, self.member)), (0, 1000, 2))
        self.app.change_access(self.member, 'approve', (None, None, 2))
        self.app = server.Access(self.path, self.origin, self.owner)
        with self.app.db() as db:
            grant = server.grant_for(db, self.member)
            self.assertEqual(tuple(grant), (None, None, 2))
            self.assertEqual(server.grant_status(grant, 10000000000), 'active')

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


    def test_android_history_restores_by_account_and_deduplicates_retries(self):
        self.app.history_available = True
        self.app.change_access(self.member, 'approve')
        first_device = self.devices[0]
        member_token, _ = self.login(first_device)
        owner_token, _ = self.login(self.devices[1], self.owner)

        def session(token, device):
            return f'__Host-px-session={token}; __Host-px-device={device}'

        record = json.dumps({'kind': 'Optimizasyon', 'folder': 'Atölye 1', 'savedAt': 1796480000000,
                             'fields': {'f0': 'Profil'}}, ensure_ascii=False)
        create = {'id': 'work-1', 'base': 0, 'mutation': '1' * 36, 'entry': record}
        with self.http() as port:
            def sync(email, cookie, cursor=0, changes=(), origin=self.origin):
                headers = {'Origin': origin, 'Content-Type': 'application/json',
                           'Cookie': cookie, 'X-ProfilX-Account': email}
                conn = http.client.HTTPConnection('127.0.0.1', port, timeout=3)
                try:
                    conn.request('POST', '/api/android-history',
                                 json.dumps({'cursor': cursor, 'changes': changes}).encode(), headers)
                    response = conn.getresponse()
                    body = response.read()
                    return response.status, json.loads(body) if body else None
                finally:
                    conn.close()

            member = session(member_token, first_device)
            owner = session(owner_token, self.devices[1])
            self.assertEqual(sync(self.member, '')[0], 401)
            self.assertEqual(sync(self.owner, member, changes=[create])[0], 403)
            self.assertEqual(sync(self.member, member, origin='https://elsewhere.test')[0], 403)
            status, result = sync(self.member, member, changes=[create])
            self.assertEqual(status, 200)
            self.assertEqual(result['acks'], [{'id': 'work-1', 'revision': 1, 'ok': True}])
            _, result = sync(self.member, member, cursor=1, changes=[create])
            self.assertEqual(result['acks'], [{'id': 'work-1', 'revision': 1, 'ok': True}])
            self.assertEqual(result['entries'], [])
            self.assertEqual(sync(self.owner, owner)[1]['entries'], [])

            self.app.change_access(self.member, 'revoke')
            self.assertEqual(sync(self.member, member)[0], 401)
            self.app.change_access(self.member, 'approve')
            self.assertEqual(sync(self.member, member)[0], 401)
            fresh_token, _ = self.login(self.devices[2])
            fresh = session(fresh_token, self.devices[2])
            self.assertEqual(sync(self.member, fresh)[1]['entries'],
                             [{'id': 'work-1', 'revision': 1, 'entry': record}])
            delete = {**create, 'base': 1, 'mutation': '2' * 36, 'entry': None}
            self.assertEqual(sync(self.member, fresh, cursor=1, changes=[delete])[1]['entries'],
                             [{'id': 'work-1', 'revision': 2, 'entry': None}])
            stale = {**create, 'base': 1, 'mutation': '3' * 36}
            self.assertEqual(sync(self.member, fresh, cursor=2, changes=[stale])[1]['acks'],
                             [{'id': 'work-1', 'revision': 2, 'ok': False, 'entry': None}])
            self.assertEqual(sync(self.member, fresh)[1]['entries'],
                             [{'id': 'work-1', 'revision': 2, 'entry': None}])


    def test_project_share_preserves_snapshot_and_owner(self):
        self.app.history_available = True
        self.app.change_access(self.member, 'approve')
        member_token, _ = self.login(self.devices[0])
        owner_token, _ = self.login(self.devices[1], self.owner)
        member = f'__Host-px-session={member_token}; __Host-px-device={self.devices[0]}'
        owner = f'__Host-px-session={owner_token}; __Host-px-device={self.devices[1]}'
        preview = base64.b64encode(bytes.fromhex('ffd8ffe0ffd9')).decode()
        model_config = {'asset': {'version': '2.0'}, 'buffers': [{'byteLength': 4}]}
        chunk = json.dumps(model_config).encode()
        chunk += b' ' * (-len(chunk) % 4)
        little = lambda n: n.to_bytes(4, 'little')
        model = (b'glTF' + little(2) + little(32 + len(chunk)) + little(len(chunk)) +
                 b'JSON' + chunk + little(4) + b'BIN\x00' + b'\x00' * 4)

        with self.http() as port:
            def call(method, path, cookie='', data=None, form=False, origin=self.origin, extra_headers=None):
                headers = {'Cookie': cookie, 'Origin': origin,
                           'Content-Type': 'application/x-www-form-urlencoded' if form else 'application/json'}
                headers.update(extra_headers or {})
                conn = http.client.HTTPConnection('127.0.0.1', port, timeout=3)
                try:
                    payload = (urlencode(data) if form else json.dumps(data)).encode() if data is not None else None
                    conn.request(method, path, payload, headers)
                    response = conn.getresponse()
                    return response.status, response.read()
                finally:
                    conn.close()

            info = {'action': 'publish', 'title': 'Teras <projesi>', 'system': 'Pergole',
                    'width': 3200, 'height': 2500, 'depth': 2400, 'preview': preview}
            self.assertEqual(call('POST', '/api/project-share', data=info)[0], 401)
            source_video = bytes.fromhex('1a45dfa3') + bytes(range(32))
            invalid_video = {**info, 'video': {'mime': 'video/mp4', 'data': base64.b64encode(source_video).decode()}}
            self.assertEqual(call('POST', '/api/project-share', member, invalid_video)[0], 400)
            with_video = {**info, 'video': {'mime': 'video/webm', 'data': base64.b64encode(source_video).decode()}}
            status, payload = call('POST', '/api/project-share', member, with_video)
            self.assertEqual(status, 200)
            share = json.loads(payload)
            self.assertTrue(share['hasVideo'])
            token = share['token']
            path = '/project-share/' + token
            public_page = call('GET', path)[1]
            self.assertIn(b'Teras &lt;projesi&gt;', public_page)
            self.assertIn(b'<video controls', public_page)
            self.assertEqual(call('GET', path + '/video'), (200, source_video))
            self.assertEqual(call('GET', path + '/video', extra_headers={'Range': 'bytes=2-8'}), (206, source_video[2:9]))
            self.assertEqual(call('HEAD', path + '/video'), (200, b''))
            self.assertEqual(call('GET', path + '/video', extra_headers={'Range': 'bytes=89-'})[0], 416)
            self.assertEqual(call('POST', '/api/project-share', owner, {'action':'status', 'token':token})[0], 404)
            self.assertEqual(call('POST', path, data={'decision':'approved'}, form=True, origin='https://elsewhere.test')[0], 403)
            self.assertEqual(call('POST', path, data={'decision':'approved'}, form=True)[0], 303)
            self.assertEqual(call('POST', path, data={'decision':'changes'}, form=True)[0], 303)
            result = call('POST', '/api/project-share', member, {'action':'status', 'token':token})
            self.assertEqual(json.loads(result[1])['status'], 'approved')
            self.assertEqual(call('POST', '/api/project-share', data={'action':'feedback'})[0], 401)
            self.assertEqual(call('GET', '/api/android-feedback')[0], 401)
            self.assertEqual(json.loads(call('GET', '/api/android-feedback', owner)[1])['entries'], [])
            android_feedback = json.loads(call('GET', '/api/android-feedback', member)[1])['entries']
            self.assertEqual([(row['token'], row['decision']) for row in android_feedback], [(token, 'approved')])
            self.assertEqual(call('GET', '/api/android-feedback?since=invalid', member)[0], 400)
            later = android_feedback[0]['created'] + 1
            self.assertEqual(json.loads(call('GET', f'/api/android-feedback?since={later}', member)[1])['entries'], [])
            own_feed = json.loads(call('POST', '/api/project-share', member, {'action':'feedback'})[1])
            self.assertEqual(own_feed['unread'], 1)
            self.assertEqual([row['decision'] for row in own_feed['entries']], ['approved'])
            self.assertEqual(json.loads(call('POST', '/api/project-share', owner, {'action':'feedback'})[1])['entries'], [])
            self.assertEqual(call('POST', '/api/project-share', owner, {'action':'feedback-read', 'tokens':[token]})[0], 200)
            self.assertEqual(json.loads(call('POST', '/api/project-share', member, {'action':'feedback'})[1])['unread'], 1)
            self.assertEqual(call('POST', '/api/project-share', member, {'action':'feedback-read', 'tokens':[token]})[0], 200)
            self.assertEqual(json.loads(call('POST', '/api/project-share', member, {'action':'feedback'})[1])['unread'], 0)
            self.assertEqual(json.loads(call('GET', '/api/android-feedback', member)[1])['entries'], [])
            self.assertEqual(call('POST', '/api/project-share', member, {'action':'revoke', 'token':token})[0], 200)
            self.assertEqual(call('GET', path)[0], 404)
            self.assertEqual(call('GET', path + '/video')[0], 404)
            changed_token = json.loads(call('POST', '/api/project-share', member, info)[1])['token']
            self.assertEqual(call('POST', '/project-share/' + changed_token, data={'decision':'changes'}, form=True)[0], 303)
            feedback = json.loads(call('POST', '/api/project-share', member, {'action':'feedback'})[1])
            self.assertEqual({row['decision'] for row in feedback['entries']}, {'approved', 'changes'})

            result = call('POST', '/api/project-share', member,
                          {'action':'model', 'model':base64.b64encode(model).decode()})
            self.assertEqual(result[0], 200)
            model_path = '/project-model/' + json.loads(result[1])['token'] + '.glb'
            self.assertEqual(call('GET', model_path), (200, model))
            self.assertEqual(call('HEAD', model_path), (200, b''))
            self.now += 3601
            self.assertEqual(call('GET', model_path)[0], 404)


if __name__ == '__main__':
    unittest.main()
