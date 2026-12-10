"""Serve the desktop workshop routes alongside the existing ProfilX access service."""
import hashlib
import hmac
import json
import os
import re
import uuid
from pathlib import Path
from urllib.parse import urlsplit

import chat_backup
import server


class DesktopRequest(server.Request):
    def do_POST(self):
        path = urlsplit(self.path).path
        if path not in ('/api/desktop-dealer', '/api/desktop-history'):
            return super().do_POST()

        self.close_connection = True
        email, cookies = self.authenticated()
        if not email:
            self.reply(401)
            return
        if self.headers.get('Origin') != self.app.origin:
            self.reply(403)
            return
        if path == '/api/desktop-history':
            self.desktop_history(email, cookies)
        else:
            self.desktop_dealer(email, cookies)

    def project_feedback_action(self, email, action, body, cookies):
        operation = body.get('operation') if action == 'feedback' else None
        if operation not in ('remove', 'production', 'save-production'):
            return super().project_feedback_action(email, action, body, cookies)
        token = body.get('token')
        if not isinstance(token, str) or not re.fullmatch(server.PROJECT_SHARE_TOKEN, token):
            self.reply(400)
            return
        if operation == 'save-production':
            self.save_production_snapshot(email, token, body.get('snapshot'), cookies)
            return
        with self.app.db(serialize=True) as db:
            if operation == 'remove':
                db.execute('DELETE FROM project_feedback WHERE email=? AND token=?', (email, token))
            else:
                notice = db.execute('SELECT decision,created FROM project_feedback WHERE email=? AND token=?',
                                    (email, token)).fetchone()
                if notice and notice['decision'] == 'approved':
                    row = db.execute('SELECT snapshot FROM project_production WHERE email=? AND token=?',
                                     (email, token)).fetchone()
        if operation == 'remove':
            self.project_share_json({'ok': True}, cookies)
        elif not notice or notice['decision'] != 'approved':
            self.reply(404)
        else:
            self.project_share_json({'approved': True, 'snapshot': row['snapshot'] if row else None,
                                     'url': self.app.origin + '/project-share/' + token}, cookies)

    def save_production_snapshot(self, email, token, snapshot, cookies):
        try:
            if not isinstance(snapshot, str) or len(snapshot.encode()) > 300 * 1024:
                raise ValueError('snapshot size')
            project = json.loads(snapshot)
            if (not isinstance(project, dict) or not isinstance(project.get('id'), str)
                    or not re.fullmatch(r'[0-9a-f-]{36}', project['id'])
                    or not isinstance(project.get('system'), str)):
                raise ValueError('project identity')
        except (ValueError, RecursionError, UnicodeError):
            self.reply(400)
            return
        with self.app.db(serialize=True) as db:
            pending = db.execute("""SELECT token FROM project_shares WHERE token=? AND email=?
                                   AND kind='approval' AND decision='pending' AND expires>?""",
                                 (token, email, server.timestamp())).fetchone()
            if pending:
                db.execute("""INSERT INTO project_production (email,token,snapshot) VALUES (?,?,?)
                              ON CONFLICT (email,token) DO NOTHING""", (email, token, snapshot))
        if pending:
            self.project_share_json({'ok': True}, cookies)
        else:
            self.reply(404)

    def desktop_dealer(self, email, cookies):
        verifier = server.ROOT / 'desktop-dealer.sha256'
        catalog = server.ROOT / 'desktop-dealer.json'
        if not verifier.is_file() or not catalog.is_file():
            self.reply(503)
            return
        expected = verifier.read_text(encoding='ascii').strip()
        if not re.fullmatch(r'[0-9a-f]{64}', expected):
            self.reply(503)
            return
        value = self.read_form()
        password = value.get('password') if value else None
        if not isinstance(password, str) or not 1 <= len(password) <= 128:
            self.reply(400)
            return
        if not self.app.rate('desktop-dealer:' + email, 12, 3600):
            self.reply(429)
            return
        if not hmac.compare_digest(hashlib.sha256(password.encode()).hexdigest(), expected):
            self.reply(403)
            return
        self.reply(200, catalog.read_bytes(), 'application/json; charset=utf-8', cookies=cookies)

    def desktop_history(self, email, cookies):
        if not self.app.history_available:
            self.reply(503)
            return
        length = self.headers.get('Content-Length', '')
        if not length.isdecimal() or len(length) > 4 or not 2 <= int(length) <= 2048 or self.headers.get('Transfer-Encoding'):
            self.reply(400)
            return
        if self.headers.get_content_type() != 'application/json':
            self.reply(415)
            return
        try:
            request = json.loads(self.rfile.read(int(length)))
            cursor = request.get('cursor')
            clear = request.get('clear', False)
            if type(cursor) is not int or not 0 <= cursor < 2**53 or request.get('changes') != [] or type(clear) is not bool:
                raise ValueError('history cursor')
        except (AttributeError, OSError, ValueError, RecursionError):
            self.reply(400)
            return
        if clear:
            with self.app.db(serialize=True) as db:
                self.clear_operation_history(db, email, str(uuid.uuid4()))
            self.project_share_json({'cleared': True}, cookies)
            return
        with self.app.db() as db:
            rows = db.execute('''SELECT id,revision,payload FROM operation_history
                                 WHERE email=? AND revision<? AND payload IS NOT NULL
                                 ORDER BY revision DESC LIMIT 26''', (email, cursor or 2**53)).fetchall()
        entries, size = [], 0
        for row in rows[:25]:
            payload = bytes(row['payload'])
            size += len(payload)
            if entries and size > server.HISTORY_ITEM_BYTES:
                break
            entries.append({'id': row['id'], 'revision': row['revision'], 'entry': payload.decode()})
        self.project_share_json({'entries': entries, 'cursor': entries[-1]['revision'] if entries else cursor,
                                 'more': len(rows) > len(entries)}, cookies)


def initialize_feedback(access):
    with access.db() as db:
        db.execute("""CREATE TABLE IF NOT EXISTS project_production (
                      email TEXT NOT NULL REFERENCES accounts(email) ON DELETE CASCADE,
                      token TEXT NOT NULL, snapshot TEXT NOT NULL, PRIMARY KEY (email,token))""")

def serve():
    os.umask(0o077)
    directory = Path(os.getenv('PROFILX_DATA', str(server.ROOT / 'data')))
    directory.mkdir(mode=0o700, parents=True, exist_ok=True)
    origin = os.getenv('PROFILX_ORIGIN') or os.getenv('RENDER_EXTERNAL_URL')
    if not origin:
        raise SystemExit('PROFILX_ORIGIN değişkenine giriş sunucusunun HTTPS adresini girin.')
    database_url = os.getenv('PROFILX_DATABASE_URL')
    bind = os.getenv('PROFILX_BIND', '127.0.0.1')
    port = int(os.getenv('PROFILX_PORT') or os.getenv('PORT', '8787'))
    brevo_configured = bool(os.getenv('PROFILX_BREVO_API_KEY') and os.getenv('PROFILX_BREVO_FROM'))
    gmail_configured = os.getenv('PROFILX_EMAIL_PROVIDER') == 'gmail' and all(server.gmail_settings().values())
    if os.getenv('PROFILX_REQUIRE_CLOUD') == '1' and not (database_url and (brevo_configured or gmail_configured)):
        with server.ThreadingHTTPServer((bind, port), server.CloudSetupPending) as pending:
            pending.serve_forever()
        return
    access = server.Access(directory / 'access.sqlite3', origin, os.environ['PROFILX_OWNER_GMAIL'],
                           database_url=database_url)
    initialize_feedback(access)
    with chat_backup.scheduled(access), server.ThreadingHTTPServer((bind, port), DesktopRequest) as instance:
        instance.access = access
        instance.serve_forever()


if __name__ == '__main__':
    serve()
