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

from chat_interaction import HEARTBEAT_MS, notice_visibility, display_company, notification_filter

SCHEMA = (
    '''CREATE TABLE IF NOT EXISTS chat_push_devices (
       device TEXT PRIMARY KEY, token TEXT NOT NULL UNIQUE,
       profile TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE, updated BIGINT NOT NULL)''',
)
SLOTS = threading.BoundedSemaphore(24)
EXECUTOR = ThreadPoolExecutor(max_workers=4, thread_name_prefix='chat-push-direct')
CALL_SLOTS = threading.BoundedSemaphore(12)
CALL_EXECUTOR = ThreadPoolExecutor(max_workers=3, thread_name_prefix='chat-push-call')
BROADCAST_SLOTS = threading.BoundedSemaphore(12)
BROADCAST_EXECUTOR = ThreadPoolExecutor(max_workers=1, thread_name_prefix='chat-push-broadcast')
BROADCAST_SENDERS = ThreadPoolExecutor(max_workers=8, thread_name_prefix='chat-push-device')
CREDENTIALS_LOCK = threading.Lock()
CREDENTIALS = None


def register(db, device, profile, token):
    if not device or not isinstance(token, str) or not re.fullmatch(r'[A-Za-z0-9_:\-]{40,512}', token):
        raise ValueError('Bildirim cihazı doğrulanamadı.')
    digest = hashlib.sha256(device.encode()).hexdigest()
    db.execute('DELETE FROM chat_push_devices WHERE device=? OR token=?', (digest, token))
    db.execute('INSERT INTO chat_push_devices(device,token,profile,updated) VALUES(?,?,?,?)',
               (digest, token, profile, int(time.time())))


def wake(app, subject, *, broadcast=False, call=False):
    slots, executor = ((CALL_SLOTS, CALL_EXECUTOR) if call else
                       (BROADCAST_SLOTS, BROADCAST_EXECUTOR) if broadcast else (SLOTS, EXECUTOR))
    if not os.getenv('PROFILX_FCM_SERVICE_ACCOUNT'):
        if call: logging.warning('Call push unavailable: FCM credentials missing')
        return
    if not slots.acquire(blocking=False):
        if call: logging.warning('Call push queue full')
        return
    try:
        executor.submit(deliver, app, subject, broadcast=broadcast, slots=slots)
    except RuntimeError:
        slots.release()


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


def send_notice(endpoint, token, registration, item, subject):
    data = {'type': 'chat', 'event': item['id'], 'recipient': item['profile']}
    ttl = 86400
    if item['kind'] == 'call':
        data['call'] = subject
        if item['call_status'] == 'ringing':
            ttl = max(0, (item['call_expires'] - int(time.time() * 1000) + 999) // 1000)
            if not ttl:
                return None
            data.update(expires=str(item['call_expires']), caller=item['sender'],
                        caller_name=str(item['caller_name'] or ''), caller_company=display_company(item['caller_company'] or ''))
        else:
            ttl = 45
            data['call_closed'] = '1'
    else:
        if item['kind'] == 'general_call':
            ttl = 35
        data.update(kind=item['kind'], created=str(item['created']))
        group = item['group_room'] or item['message_room']
        if group and group.startswith('group:'):
            data['peer'] = group
        elif item['private_peer']:
            data['peer'] = item['sender']
        if item['kind'] in ('message', 'mention', 'reply'):
            data.update(sender_name=item['sender_name'] or '', sender_company=display_company(item['sender_company'] or ''),
                        preview=' '.join((item['preview'] or '').split())[:180])
        if item['attachment_kind']:
            data['content_kind'] = item['attachment_kind']
        elif item['has_link']:
            data['content_kind'] = 'link'
    payload = {'message': {'token': registration, 'data': data,
                           'android': {'priority': 'high', 'ttl': f'{ttl}s'}}}
    request = Request(endpoint, data=json.dumps(payload).encode(), method='POST',
                      headers={'Authorization': 'Bearer ' + token, 'Content-Type': 'application/json'})
    try:
        with urlopen(request, timeout=7) as response:
            response.read(4096)
            if item['kind'] == 'call': logging.info('Call push accepted by FCM')
    except HTTPError as error:
        if error.code == 404 and b'UNREGISTERED' in error.read(16384):
            return registration
        if error.code != 429:
            logging.warning('Sohbet bildirimi FCM HTTP %d ile reddedildi.', error.code)
    except OSError as error:
        logging.warning('Sohbet bildirimi iletilemedi (%s).', type(error).__name__)
    return None


def deliver(app, subject, *, broadcast=False, slots=SLOTS):
    try:
        now = int(time.time())
        with app.db() as db:
            rows = db.execute(f'''SELECT n.id,n.kind,n.created,n.sender,d.token,d.profile,c.expires AS call_expires,
              c.status AS call_status,m.recipient AS private_peer,m.room AS message_room,gc.room AS group_room,aft.kind AS attachment_kind,l.message AS has_link,
              caller.first_name AS caller_name,caller.company AS caller_company,
              sender.first_name AS sender_name,sender.company AS sender_company,
              CASE WHEN erased.message IS NULL THEN m.body ELSE NULL END AS preview
              FROM chat_notices n JOIN chat_profiles sender ON sender.id=n.sender
              LEFT JOIN chat_calls c ON c.id=n.subject AND n.kind='call'
              LEFT JOIN chat_group_calls gc ON gc.call=n.subject AND n.kind='general_call'
              LEFT JOIN chat_profiles caller ON caller.id=c.caller
              LEFT JOIN chat_messages m ON m.id=n.subject AND n.kind IN ('message','mention','reply')
              LEFT JOIN chat_retractions erased ON erased.message=m.id
              LEFT JOIN chat_attachments aft ON aft.message=m.id
              LEFT JOIN chat_links l ON l.message=m.id
              JOIN chat_push_devices d ON (n.recipient=d.profile OR n.recipient IS NULL)
              JOIN chat_profiles p ON p.id=d.profile
              JOIN approvals a ON a.email=p.email
              LEFT JOIN access_plans ap ON ap.email=p.email
              WHERE n.subject=? AND n.sender<>p.id
              AND NOT EXISTS (SELECT 1 FROM chat_history_clears hidden
                  WHERE hidden.room=m.room AND hidden.viewer=p.id AND m.created<=hidden.cleared)
              {notice_visibility('p.id')}
              {notification_filter('p.id', close_push=True)}
              AND (n.kind<>'general_call' OR EXISTS (
                  SELECT 1 FROM chat_general_call r JOIN chat_general_call_members g ON g.room=r.id
                  WHERE r.id=n.subject AND r.expires>? AND g.seen>?))
              AND (n.kind<>'call' OR (c.status='ringing' AND c.expires>?) OR c.status IN ('active','ended','declined'))
              AND (p.email=? OR ((ap.starts IS NULL OR ap.starts<=?) AND (ap.ends IS NULL OR ap.ends>?)))
              AND (EXISTS (SELECT 1 FROM member_sessions s WHERE s.email=p.email AND s.device=d.device AND s.expires>?)
              OR EXISTS (SELECT 1 FROM owner_sessions s WHERE s.email=p.email AND s.device=d.device AND s.expires>?))
              ORDER BY CASE WHEN n.recipient IS NOT NULL THEN 0 ELSE 1 END, n.id LIMIT 1000''',
                              (subject, now * 1000, now * 1000 - HEARTBEAT_MS, now * 1000, app.owner, now, now, now, now)).fetchall()
        targets = {}
        for item in rows:
            targets.setdefault(item['token'], item)
        if not targets:
            logging.info('Push skipped: no eligible registered devices')
            return
        project, token = bearer()
        if not re.fullmatch(r'[a-z0-9-]{4,64}', project or ''):
            return
        endpoint = f'https://fcm.googleapis.com/v1/projects/{project}/messages:send'
        def dispatch(target):
            registration, item = target
            return send_notice(endpoint, token, registration, item, subject)

        results = (BROADCAST_SENDERS.map(dispatch, targets.items()) if broadcast
                   else map(dispatch, targets.items()))
        stale = [(registration,) for registration in results if registration]
        if stale:
            with app.db() as db:
                for registration in stale:
                    db.execute('DELETE FROM chat_push_devices WHERE token=?', registration)
    except Exception as error:
        # The durable notice journal remains available when push is unavailable.
        logging.warning('Sohbet bildirimi hazırlanamadı (%s).', type(error).__name__)
    finally:
        slots.release()
