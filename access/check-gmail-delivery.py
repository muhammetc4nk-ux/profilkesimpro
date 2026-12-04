"""Exercise registration and the owner notice with an isolated database and mailbox."""
import http.client
import json
import os
import secrets
import tempfile
import threading
from hashlib import sha256
from pathlib import Path
from urllib.error import HTTPError
from urllib.parse import urlencode

import server


def submit(port, path, form, cookie=''):
    headers = {'Origin': 'https://profilx.test',
               'Content-Type': 'application/x-www-form-urlencoded', 'Cookie': cookie}
    conn = http.client.HTTPConnection('127.0.0.1', port, timeout=25)
    try:
        conn.request('POST', path, urlencode(form), headers)
        response = conn.getresponse()
        return response.status, response.getheader('Set-Cookie'), response.read().decode()
    finally:
        conn.close()


def run(sender):
    delivered = {}

    def send_code(recipient, code):
        assert recipient == sender
        try:
            server.send_email(recipient, 'ProfilX test doğrulama kodu',
                              f'Bu bir test e-postasıdır. ProfilX doğrulama kodu: {code}')
        except HTTPError as error:
            diagnostic = f'HTTP {error.code}'
            try:
                payload = json.load(error)
            except (ValueError, OSError):
                payload = {}
            detail = payload.get('error') if isinstance(payload, dict) else None
            if detail == 'unauthorized_client':
                _, settings = server.cloud_email_config()
                client_fingerprint = sha256(settings['CLIENT_ID'].encode()).hexdigest()[:12]
                print(f'OAuth client ID fingerprint: {client_fingerprint}', flush=True)
            if isinstance(detail, str) and detail in {
                'invalid_client', 'invalid_grant', 'invalid_scope', 'unauthorized_client',
                'access_denied', 'invalid_request',
            }:
                diagnostic += f' ({detail})'
            elif isinstance(detail, dict):
                status = detail.get('status')
                if isinstance(status, str) and status in {
                    'PERMISSION_DENIED', 'UNAUTHENTICATED', 'INVALID_ARGUMENT',
                    'FAILED_PRECONDITION', 'RESOURCE_EXHAUSTED',
                }:
                    diagnostic += f' ({status})'
                errors = detail.get('errors')
                if isinstance(errors, list):
                    for entry in errors:
                        reason = entry.get('reason') if isinstance(entry, dict) else None
                        if isinstance(reason, str) and reason in {
                            'accessNotConfigured', 'insufficientPermissions', 'authError',
                            'forbidden', 'rateLimitExceeded', 'userRateLimitExceeded',
                        }:
                            diagnostic += f' ({reason})'
                            break
            print('Google rejected the registration email request: ' + diagnostic, flush=True)
            raise
        except (OSError, ValueError) as error:
            print('Registration email failed with ' + type(error).__name__, flush=True)
            raise
        delivered['code'] = code

    def send_notice(recipient, subject, body):
        assert recipient == sender
        server.send_email(recipient, '[TEST] ' + subject, body)
        delivered['notice'] = True

    os.environ.update(PROFILX_KVKK_CONTROLLER='ProfilX — test ortamı',
                      PROFILX_KVKK_CONTACT='Otomatik gönderim testi',
                      PROFILX_KVKK_TRANSFERS='Yalnızca test sahibinin Gmail adresi kullanılır.')
    os.environ.pop('PROFILX_KVKK_REQUEST_KEY', None)

    password = secrets.token_urlsafe(24)
    with tempfile.TemporaryDirectory() as temp:
        app = server.Access(Path(temp) / 'test.sqlite3', 'https://profilx.test', sender,
                            mailer=send_code, notice_mailer=send_notice)
        with server.build_server(app, port=0) as instance:
            thread = threading.Thread(target=instance.serve_forever)
            thread.start()
            try:
                port = instance.server_port
                status, cookie, _ = submit(port, '/register', {
                    'email': sender, 'password': password, 'password_repeat': password,
                    'app': 'android', 'privacy_ack': app.registration_revision,
                })
                assert status == 200 and cookie and delivered.get('code'), 'Registration email failed.'
                print('Gmail accepted the registration test email.')
                assert not app.deliver_notice_email()
                status, _, page = submit(port, '/verify', {'app': 'android', 'code': delivered['code']},
                                         cookie.split(';', 1)[0])
                assert status == 200 and 'Gmail doğrulandı' in page, 'Registration verification failed.'
                assert app.deliver_notice_email() and delivered.get('notice'), 'Owner notice email failed.'
                assert not app.deliver_notice_email(), 'An unexpected second notice was queued.'
                print('Gmail accepted the KVKK notice test email.')
            finally:
                instance.shutdown()
                thread.join()


if __name__ == '__main__':
    provider, settings = server.cloud_email_config()
    if provider != 'gmail' or not all(settings.values()):
        print('Gmail delivery check skipped until all test environment secrets are set.')
        raise SystemExit
    try:
        run(server.canonical_gmail(settings['FROM']))
    except AssertionError as error:
        raise SystemExit(str(error) or 'ProfilX test did not complete.') from None
    except HTTPError as error:
        raise SystemExit(f'Gmail API returned HTTP {error.code}.') from None
    except (OSError, ValueError) as error:
        raise SystemExit(f'Gmail delivery check failed: {type(error).__name__}.') from None
