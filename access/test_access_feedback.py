import http.client
import json
import secrets
import tempfile
import threading
import unittest
from pathlib import Path

import server
from desktop_server import DesktopRequest, initialize_feedback


class ProductionFeedbackTest(unittest.TestCase):
    origin = 'https://profilx.test'

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.owner, self.member = (f'{secrets.token_hex(8)}@gmail.com' for _ in range(2))
        self.devices = [secrets.token_urlsafe(32) for _ in range(2)]
        self.password = secrets.token_urlsafe(24)
        self.app = server.Access(Path(folder.name) / 'access.sqlite3', self.origin, self.owner)
        with self.app.db() as db:
            for account in (self.owner, self.member):
                salt = secrets.token_bytes(16)
                db.execute('INSERT INTO accounts VALUES (?,?,?,?,NULL)',
                           (account, salt, server.digest_password(self.password, salt), 1))

    def login(self, device, account):
        return self.app.login(account, self.password, device)

    def test_notification_production_snapshot_is_owner_bound_and_removal_keeps_approval(self):
        self.app.history_available = True
        self.app.change_access(self.member, 'approve')
        initialize_feedback(self.app)
        snapshot = json.dumps(dict(id='0716bc50-5634-40a4-a8dd-da5ce0b3788e', system='folding', name='İmalat'))
        token = 'a' * 32
        with self.app.db() as db:
            db.execute('INSERT INTO project_shares VALUES (?,?,?,?,?,?,?,?)',
                       (token, self.member, 'approval', server.timestamp() + 600, '{"title":"İmalat"}', b'preview', 'pending', 0))
        sessions = {}
        for account, device in zip((self.member, self.owner), self.devices):
            session, _ = self.login(device, account)
            sessions[account] = f'__Host-px-session={session}; __Host-px-device={device}'
        with server.ThreadingHTTPServer(('127.0.0.1', 0), DesktopRequest) as service:
            service.access = self.app
            thread = threading.Thread(target=service.serve_forever)
            thread.start()
            try:
                def request(account, operation=None, **fields):
                    headers = {'Cookie': sessions[account], 'Origin': self.origin, 'Content-Type': 'application/json'}
                    payload = json.dumps(dict(action='feedback', token=token, operation=operation, **fields))
                    conn = http.client.HTTPConnection('127.0.0.1', service.server_port, timeout=3)
                    try:
                        conn.request('POST', '/api/project-share', payload, headers)
                        response = conn.getresponse()
                        body = response.read()
                        return response.status, json.loads(body) if body else None
                    finally:
                        conn.close()

                self.assertEqual(request(self.owner, 'save-production', snapshot=snapshot)[0], 404)
                self.assertEqual(request(self.member, 'save-production', snapshot=snapshot)[0], 200)
                self.assertEqual(request(self.member, 'production')[0], 404)
                with self.app.db() as db:
                    db.execute("UPDATE project_shares SET decision='approved' WHERE token=?", (token,))
                    db.execute('INSERT INTO project_feedback (email,token,title,decision,created) VALUES (?,?,?,?,?)',
                               (self.member, token, 'İmalat', 'approved', 1))
                self.assertEqual(request(self.owner, 'production')[0], 404)
                self.assertEqual(request(self.member, 'production')[1]['snapshot'], snapshot)
                self.assertEqual(request(self.owner, 'remove')[0], 200)
                self.assertEqual(request(self.member, 'production')[0], 200)
                self.assertEqual(request(self.member, 'remove')[0], 200)
                self.assertEqual(request(self.member)[1]['entries'], [])
                with self.app.db() as db:
                    self.assertEqual(db.execute('SELECT decision FROM project_shares WHERE token=?',
                                                (token,)).fetchone()['decision'], 'approved')
            finally:
                service.shutdown()
                thread.join()
