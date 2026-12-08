"""Wake a signed-in Android device without sending chat content to Firebase."""
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
import logging
import os
import re
import threading
import time
from urllib.error import HTTPError
from urllib.request import Request, urlopen

SCHEMA = (
    '''CREATE TABLE IF NOT EXISTS chat_push_devices (
       device TEXT PRIMARY KEY, token TEXT NOT NULL UNIQUE,
       profile TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE, updated BIGINT NOT NULL)''',
)
SLOTS = threading.BoundedSemaphore(24)
EXECUTOR = ThreadPoolExecutor(max_workers=2, thread_name_prefix='chat-push')
CREDENTIALS_LOCK = threading.Lock()
CREDENTIALS = None


def register(db, device, profile, token):
    if not device or not isinstance(token, str) or not re.fullmatch(r'[A-Za-z0-9_:\-]{40,512}', token):
        raise ValueError('Bildirim cihazı doğrulanamadı.')
    digest = hashlib.sha256(device.encode()).hexdigest()
    db.execute('DELETE FROM chat_push_devices WHERE device=? OR token=?', (digest, token))
    db.execute('INSERT INTO chat_push_devices(device,token,profile,updated) VALUES(?,?,?,?)',
               (digest, token, profile, int(time.time())))


def wake(app, subject):
    if not os.getenv('PROFILX_FCM_SERVICE_ACCOUNT') or not SLOTS.acquire(blocking=False):
        return
    try:
        EXECUTOR.submit(deliver, app, subject)
    except RuntimeError:
        SLOTS.release()


def bearer():
    global CREDENTIALS
    from google.auth.transport.requests import Request as GoogleRequest
    from google.oauth2.service_account import Credentials

    with CREDENTIALS_LOCK:
        if CREDENTIALS is None:
            account = json.loads(os.environ['PROFILX_FCM_SERVICE_ACCOUNT'])
            CREDENTIALS = Credentials.from_service_account_info(
                account, scopes=['https://www.googleapis.com/auth/firebase.messaging'])
        if not CREDENTIALS.valid:
            http = GoogleRequest()
            CREDENTIALS.refresh(lambda *args, **kwargs: http(*args, **{**kwargs, 'timeout': 8}))
        return CREDENTIALS.project_id, CREDENTIALS.token


def deliver(app, subject):
    try:
        now = int(time.time())
        with app.db() as db:
            rows = db.execute('''SELECT n.id,n.kind,d.token,d.profile,c.expires AS call_expires,c.status AS call_status FROM chat_notices n
              LEFT JOIN chat_calls c ON c.id=n.subject AND n.kind='call'
              JOIN chat_push_devices d ON (n.recipient=d.profile OR n.recipient IS NULL)
              JOIN chat_profiles p ON p.id=d.profile
              JOIN approvals a ON a.email=p.email
              LEFT JOIN access_plans ap ON ap.email=p.email
              WHERE n.subject=? AND n.sender<>p.id
              AND (n.kind<>'call' OR (c.status='ringing' AND c.expires>?) OR c.status IN ('active','ended','declined'))
              AND (p.email=? OR ((ap.starts IS NULL OR ap.starts<=?) AND (ap.ends IS NULL OR ap.ends>?)))
              AND (EXISTS (SELECT 1 FROM member_sessions s WHERE s.email=p.email AND s.device=d.device AND s.expires>?)
              OR EXISTS (SELECT 1 FROM owner_sessions s WHERE s.email=p.email AND s.device=d.device AND s.expires>?))
              ORDER BY CASE WHEN n.recipient IS NOT NULL THEN 0 ELSE 1 END, n.id LIMIT 1000''',
                              (subject, now * 1000, app.owner, now, now, now, now)).fetchall()
        targets = {}
        for item in rows:
            targets.setdefault(item['token'], item)
        if not targets:
            return
        project, token = bearer()
        if not re.fullmatch(r'[a-z0-9-]{4,64}', project or ''):
            return
        endpoint = f'https://fcm.googleapis.com/v1/projects/{project}/messages:send'
        stale = []
        for registration, item in targets.items():
            data = {'type': 'chat', 'event': item['id']}
            ttl = 86400
            if item['kind'] == 'call':
                data.update(call=subject, recipient=item['profile'])
                if item['call_status'] == 'ringing':
                    ttl = max(0, (item['call_expires'] - int(time.time() * 1000) + 999) // 1000)
                    if not ttl:
                        continue
                    data['expires'] = str(item['call_expires'])
                else:
                    ttl = 45
                    data['call_closed'] = '1'
            payload = {'message': {'token': registration, 'data': data,
                                   'android': {'priority': 'high', 'ttl': f'{ttl}s'}}}
            request = Request(endpoint, data=json.dumps(payload).encode(), method='POST',
                              headers={'Authorization': 'Bearer ' + token, 'Content-Type': 'application/json'})
            try:
                with urlopen(request, timeout=7) as response:
                    response.read(4096)
            except HTTPError as error:
                if error.code == 404:
                    report = error.read(16384)
                    if b'UNREGISTERED' in report:
                        stale.append(registration)
                elif error.code != 429:
                    logging.warning('Sohbet bildirimi FCM HTTP %d ile reddedildi.', error.code)
            except OSError as error:
                logging.warning('Sohbet bildirimi iletilemedi (%s).', type(error).__name__)
        if stale:
            with app.db() as db:
                for registration in stale:
                    db.execute('DELETE FROM chat_push_devices WHERE token=?', (registration,))
    except Exception as error:
        # The durable notice journal remains available when push is unavailable.
        logging.warning('Sohbet bildirimi hazırlanamadı (%s).', type(error).__name__)
    finally:
        SLOTS.release()
