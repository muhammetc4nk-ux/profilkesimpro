"""Serve the desktop workshop routes alongside the existing ProfilX access service."""
import hashlib
import hmac
import json
import os
import re
from pathlib import Path
from urllib.parse import urlsplit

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
            if type(cursor) is not int or not 0 <= cursor < 2**53 or request.get('changes') != []:
                raise ValueError('history cursor')
        except (AttributeError, OSError, ValueError, RecursionError):
            self.reply(400)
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
    with server.ThreadingHTTPServer((bind, port), DesktopRequest) as instance:
        instance.access = access
        instance.serve_forever()


if __name__ == '__main__':
    serve()
