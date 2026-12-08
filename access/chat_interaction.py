"""Chat replies, notification journal and two-party call signaling."""
from concurrent.futures import ThreadPoolExecutor
from functools import lru_cache
from http.client import HTTPException, HTTPSConnection
import json
import logging
import os
import re
import threading
import time
import uuid

ID = re.compile('[0-9a-f]{32}')
RING_MS = 45_000
CALL_MS = 3 * 60 * 60 * 1000
HEARTBEAT_MS = 35_000
TURN_TTL_SECONDS = CALL_MS // 1000 + 3600
TURN_REQUESTS = threading.BoundedSemaphore(6)
TURN_WARM_SLOTS = threading.BoundedSemaphore(3)
TURN_WARM_WORKERS = ThreadPoolExecutor(max_workers=3, thread_name_prefix='call-ice-warm')
TURN_CACHE_LOCKS = tuple(threading.Lock() for _ in range(64))
TURNIX_RELAY_URL = re.compile(
    r'turns?:[a-z0-9-]+\.turnix\.io:(?:3478|443)(?:\?transport=(?:udp|tcp))?')
NOTICE_MS = 3 * 24 * 60 * 60 * 1000

SCHEMA = (
    '''CREATE TABLE IF NOT EXISTS chat_locations (
       profile TEXT PRIMARY KEY REFERENCES chat_profiles(id) ON DELETE CASCADE,
       city TEXT NOT NULL, district TEXT NOT NULL)''',
    '''CREATE TABLE IF NOT EXISTS chat_replies (
       message TEXT PRIMARY KEY REFERENCES chat_messages(id) ON DELETE CASCADE,
       original TEXT NOT NULL REFERENCES chat_messages(id) ON DELETE CASCADE)''',
    '''CREATE TABLE IF NOT EXISTS chat_retractions (
       message TEXT PRIMARY KEY REFERENCES chat_messages(id) ON DELETE CASCADE,
       retracted_at BIGINT NOT NULL)''',
    '''CREATE INDEX IF NOT EXISTS chat_retractions_recent ON chat_retractions(retracted_at DESC)''',
    '''CREATE TABLE IF NOT EXISTS chat_mentions (
       message TEXT REFERENCES chat_messages(id) ON DELETE CASCADE,
       profile TEXT REFERENCES chat_profiles(id) ON DELETE CASCADE,
       PRIMARY KEY(message,profile))''',
    '''CREATE TABLE IF NOT EXISTS chat_calls (
       id TEXT PRIMARY KEY, caller TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       callee TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       status TEXT NOT NULL, created BIGINT NOT NULL, expires BIGINT NOT NULL,
       offer TEXT NOT NULL, answer TEXT, caller_seen BIGINT NOT NULL, callee_seen BIGINT NOT NULL)''',
    '''CREATE INDEX IF NOT EXISTS chat_calls_caller ON chat_calls(caller,expires)''',
    '''CREATE INDEX IF NOT EXISTS chat_calls_callee ON chat_calls(callee,expires)''',
    '''CREATE TABLE IF NOT EXISTS chat_call_candidates (
       call TEXT NOT NULL REFERENCES chat_calls(id) ON DELETE CASCADE,
       sender TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       candidate TEXT NOT NULL, PRIMARY KEY(call,sender,candidate))''',
    '''CREATE TABLE IF NOT EXISTS chat_notices (
       id TEXT PRIMARY KEY, subject TEXT NOT NULL, kind TEXT NOT NULL,
       sender TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       recipient TEXT REFERENCES chat_profiles(id) ON DELETE CASCADE,
       created BIGINT NOT NULL)''',
    '''CREATE INDEX IF NOT EXISTS chat_notices_subject ON chat_notices(subject,recipient)''',
    '''CREATE INDEX IF NOT EXISTS chat_notices_recent ON chat_notices(created,id)''',
    '''CREATE INDEX IF NOT EXISTS chat_notices_recipient ON chat_notices(recipient,created,id)''',
    '''CREATE TABLE IF NOT EXISTS chat_notice_dismissals (
       viewer TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       notice TEXT NOT NULL REFERENCES chat_notices(id) ON DELETE CASCADE,
       PRIMARY KEY(viewer,notice))''',
)


class InteractionError(ValueError):
    def __init__(self, message, status=400):
        super().__init__(message)
        self.status = status
        self.extra = {}


def display_company(name):
    return name.replace('i', 'İ').upper()


def now_ms():
    return time.time_ns() // 1_000_000


def valid_id(value):
    return isinstance(value, str) and ID.fullmatch(value) is not None


def notice(db, subject, kind, sender, recipient, now):
    db.execute('DELETE FROM chat_notices WHERE created<?', (now - NOTICE_MS,))
    db.execute('INSERT INTO chat_notices(id,subject,kind,sender,recipient,created) VALUES(?,?,?,?,?,?)',
               (uuid.uuid4().hex, subject, kind, sender, recipient, now))


def dismiss_notices(db, member, notice_id=None):
    constraint = ' AND id=?' if notice_id else ''
    arguments = (member, member, member) + ((notice_id,) if notice_id else ())
    db.execute(f'''INSERT INTO chat_notice_dismissals(viewer,notice)
                   SELECT ?,id FROM chat_notices
                   WHERE sender<>? AND (recipient=? OR recipient IS NULL){constraint}
                   ON CONFLICT(viewer,notice) DO NOTHING''', arguments)


def notices(db, member, since, event=None, *, newest=False):
    now = now_ms()
    constraint = ' AND n.id=?' if event else ''
    order = 'n.created DESC,n.id DESC' if newest else 'n.created,n.id'
    arguments = (max(since, now - NOTICE_MS), member, member, member, member, member) + ((event,) if event else ())
    rows = db.execute(f'''SELECT n.id,n.subject,n.kind,n.created,n.sender,p.company,p.first_name,
                         m.recipient AS private_peer,c.status AS call_status,c.expires AS call_expires,
                         a.kind AS attachment_kind,l.message AS has_link
                         FROM chat_notices n JOIN chat_profiles p ON p.id=n.sender
                         LEFT JOIN chat_messages m ON m.id=n.subject
                         LEFT JOIN chat_attachments a ON a.message=m.id
                         LEFT JOIN chat_links l ON l.message=m.id
                         LEFT JOIN chat_calls c ON c.id=n.subject AND n.kind='call'
                         WHERE n.created>=? AND n.sender<>? AND (n.recipient=? OR n.recipient IS NULL)
                         AND (n.recipient IS NOT NULL OR NOT EXISTS (
                             SELECT 1 FROM chat_notices specific
                             WHERE specific.subject=n.subject AND specific.recipient=?))
                         AND NOT EXISTS (SELECT 1 FROM chat_history_clears hidden
                             WHERE hidden.room=m.room AND hidden.viewer=? AND m.created<=hidden.cleared)
                         AND NOT EXISTS (SELECT 1 FROM chat_notice_dismissals dismissed
                             WHERE dismissed.viewer=? AND dismissed.notice=n.id)
                         AND (n.kind<>'call' OR c.status IN ('ringing','ended'))
                         {constraint} ORDER BY {order} LIMIT 100''', arguments).fetchall()
    return [
        {'id': row['id'], 'kind': row['kind'], 'created': row['created'],
         'company': display_company(row['company']), 'first_name': row['first_name'],
         'peer': row['sender'] if row['private_peer'] or row['kind'] == 'call' else '',
         'content_kind': row['attachment_kind'] or ('link' if row['has_link'] else ''),
         'call_id': row['subject'] if row['kind'] == 'call' else '',
         'target': 'people' if row['kind'] in ('friend_request', 'friend_accepted', 'company_owner') else '',
         'ringing': row['call_status'] == 'ringing' and row['call_expires'] > now,
         **({'expires': row['call_expires']} if row['kind'] == 'call' else {})}
        for row in rows
    ]


def location(body):
    raw_values = [body.get(field, '') for field in ('city', 'district')]
    if any(not isinstance(value, str) for value in raw_values):
        raise InteractionError('Geçerli bir il ve ilçe gir.')
    city, district = (' '.join(value.split()) for value in raw_values)
    for value in (city, district):
        if len(value) > 50 or any(not (c.isalpha() or c in " -.'’") for c in value):
            raise InteractionError('İl ve ilçe adları en fazla 50 karakter olabilir ve harf içermelidir.')
    if bool(city) != bool(district):
        raise InteractionError('İl ve ilçeyi birlikte gir.')
    return city, district


def set_location(db, member, values):
    db.execute('''INSERT INTO chat_locations(profile,city,district) VALUES(?,?,?)
                  ON CONFLICT(profile) DO UPDATE SET city=excluded.city,district=excluded.district''',
               (member, *values))


def call_media(value):
    return [line.split()[0] for line in value.splitlines() if line.startswith('m=')]


def sdp(value, expected=None):
    if not isinstance(value, str) or not 1 <= len(value) <= 18000 or not value.startswith('v=0'):
        raise InteractionError('Arama bilgisi geçersiz.')
    media = call_media(value)
    if (media not in (['m=audio'], ['m=audio', 'm=video']) or '\x00' in value
            or (expected is not None and media != expected)):
        raise InteractionError('Aramanın ses veya görüntü bilgisi geçersiz.')
    return value


def ice_servers():
    raw = os.getenv('PROFILX_CHAT_ICE_SERVERS', '')
    if raw:
        try:
            items = json.loads(raw)
            if isinstance(items, list) and 0 < len(items) <= 5 and all(
                    isinstance(item, dict) and isinstance(item.get('urls'), str)
                    and item['urls'].startswith(('stun:', 'turn:', 'turns:')) for item in items):
                return items
        except ValueError:
            pass
    return [{'urls': 'stun:stun.l.google.com:19302'}]


@lru_cache(maxsize=512)
def turnix_credentials(token, call_id, member):
    # Cache independently for each participant in an authorized call.
    connection = HTTPSConnection('turnix.io', timeout=3)
    try:
        connection.request(
            'POST', '/api/v1/credentials/ice',
            body=json.dumps({'ttl': TURN_TTL_SECONDS}),
            headers={'Authorization': 'Bearer ' + token, 'Content-Type': 'application/json'})
        response = connection.getresponse()
        if response.status != 200:
            raise ValueError(f'TURN HTTP {response.status}')
        payload = response.read(16_385)
        if len(payload) > 16_384:
            raise ValueError('TURN yanıtı çok büyük')
        entries = json.loads(payload).get('iceServers')
        if not isinstance(entries, list):
            raise ValueError('Geçersiz TURN yanıtı')
        servers = []
        for entry in entries:
            if not isinstance(entry, dict) or not isinstance(entry.get('urls'), list):
                continue
            urls = [url for url in entry['urls'] if isinstance(url, str) and TURNIX_RELAY_URL.fullmatch(url)]
            username, credential = entry.get('username'), entry.get('credential')
            if urls and all(isinstance(value, str) and 0 < len(value) <= 512
                            for value in (username, credential)):
                servers.append({'urls': urls, 'username': username, 'credential': credential})
        if not servers:
            raise ValueError('TURN adresi bulunamadı')
        return servers
    finally:
        connection.close()


def turnix_token():
    return os.getenv('PROFILX_TURNIX_API_TOKEN', '').strip()


def call_ice_servers(call_id, member):
    servers = ice_servers()
    token = turnix_token()
    if not token:
        return servers
    lock = TURN_CACHE_LOCKS[hash((call_id, member)) % len(TURN_CACHE_LOCKS)]
    with lock:
        if not TURN_REQUESTS.acquire(blocking=False):
            return servers
        try:
            return servers + turnix_credentials(token, call_id, member)
        except (HTTPException, OSError, ValueError, AttributeError):
            logging.warning('Turnix TURN geçici kimlik bilgileri alınamadı.')
            return servers
        finally:
            TURN_REQUESTS.release()


def warm_call_ice(call_id, callee):
    if not turnix_token() or not TURN_WARM_SLOTS.acquire(blocking=False):
        return
    try:
        future = TURN_WARM_WORKERS.submit(call_ice_servers, call_id, callee)
    except RuntimeError:
        TURN_WARM_SLOTS.release()
    else:
        future.add_done_callback(lambda done: TURN_WARM_SLOTS.release())


def call_row(db, member, call_id):
    if not valid_id(call_id):
        raise InteractionError('Arama bulunamadı.', 404)
    call = db.execute('SELECT * FROM chat_calls WHERE id=? AND (caller=? OR callee=?)',
                      (call_id, member, member)).fetchone()
    if not call:
        raise InteractionError('Arama bulunamadı.', 404)
    return call


def call_state(call, member, name):
    now = now_ms()
    peer = call['callee'] if call['caller'] == member else call['caller']
    status = call['status']
    if status == 'ringing' and call['expires'] <= now:
        status = 'missed'
    if status == 'active' and (call['expires'] <= now
            or min(call['caller_seen'], call['callee_seen']) + HEARTBEAT_MS <= now):
        status = 'finished'
    return {'id': call['id'], 'peer': peer, 'name': name,
            'incoming': call['callee'] == member, 'status': status,
            'video': 'm=video' in call_media(call['offer'] or ''),
            'offer': (call['offer'] or None) if status == 'ringing' and call['callee'] == member else None,
            'answer': call['answer'] if status == 'active' and call['caller'] == member else None}


def incoming_call(db, member):
    return db.execute('''SELECT * FROM chat_calls WHERE callee=? AND status='ringing' AND expires>?
                         ORDER BY created DESC LIMIT 1''', (member, now_ms())).fetchone()


def call_candidates(db, call_id, sender):
    rows = db.execute('SELECT candidate FROM chat_call_candidates WHERE call=? AND sender=?',
                      (call_id, sender)).fetchall()
    return [json.loads(row['candidate']) for row in rows]


def save_candidates(db, call_id, sender, batch, media_count):
    if not isinstance(batch, list) or not 1 <= len(batch) <= 8:
        raise InteractionError('Sesli bağlantı adayları geçersiz.')
    remaining = 64 - db.execute('SELECT COUNT(*) AS total FROM chat_call_candidates WHERE call=? AND sender=?',
                                (call_id, sender)).fetchone()['total']
    for item in batch:
        if not isinstance(item, dict):
            raise InteractionError('Sesli bağlantı adayı geçersiz.')
        candidate, mid = item.get('candidate'), item.get('sdpMid')
        index = item.get('sdpMLineIndex')
        if (not isinstance(candidate, str) or not 1 <= len(candidate) <= 768
                or not candidate.startswith('candidate:') or not re.fullmatch(r'[ -~]+', candidate)
                or type(index) is not int or not 0 <= index < media_count or (mid is not None and
                    (not isinstance(mid, str) or not re.fullmatch(r'[A-Za-z0-9_-]{1,32}', mid)))):
            raise InteractionError('Sesli bağlantı adayı geçersiz.')
        if remaining > 0:
            value = json.dumps({'candidate': candidate, 'sdpMid': mid, 'sdpMLineIndex': index}, separators=(',', ':'))
            remaining -= db.execute('''INSERT INTO chat_call_candidates VALUES(?,?,?)
                                       ON CONFLICT(call,sender,candidate) DO NOTHING''',
                                    (call_id, sender, value)).rowcount


def update_call(db, member, body, check_peer):
    action = body['action']
    now = now_ms()
    if action == 'call_start':
        peer = body.get('peer')
        if not valid_id(peer) or peer == member:
            raise InteractionError('Aranacak kişiyi seç.')
        check_peer(peer)
        offer = sdp(body['offer']) if 'offer' in body else ''
        db.execute('DELETE FROM chat_calls WHERE expires<?', (now - NOTICE_MS,))
        busy = db.execute('''SELECT 1 FROM chat_calls WHERE (caller IN (?,?) OR callee IN (?,?))
                             AND expires>? AND
                             (status='ringing' OR (status='active' AND caller_seen>? AND callee_seen>?))''',
                          (member, peer, member, peer, now, now - HEARTBEAT_MS, now - HEARTBEAT_MS)).fetchone()
        if busy:
            raise InteractionError('Bir arama zaten devam ediyor.', 409)
        call_id = uuid.uuid4().hex
        db.execute('INSERT INTO chat_calls VALUES(?,?,?,?,?,?,?,NULL,?,?)',
                   (call_id, member, peer, 'ringing', now, now + RING_MS, offer, now, now))
        notice(db, call_id, 'call', member, peer, now)
        return {'id': call_id, 'ice': ice_servers(), 'managed_turn': bool(turnix_token()),
                '_notify': call_id, '_warm_ice': (call_id, peer)}
    call = call_row(db, member, body.get('id'))
    peer = call['callee'] if call['caller'] == member else call['caller']
    if action == 'call_candidates':
        check_peer(peer)
        if call_state(call, member, '')['status'] not in ('ringing', 'active'):
            raise InteractionError('Arama sona erdi.', 409)
        save_candidates(db, call['id'], member, body.get('candidates'),
                        max(1, len(call_media(call['offer'] or ''))))
    elif action == 'call_offer':
        check_peer(peer)
        if call['caller'] != member or call['status'] != 'ringing' or call['expires'] <= now or call['offer']:
            raise InteractionError('Arama bağlantısı artık güncellenemiyor.', 409)
        db.execute('UPDATE chat_calls SET offer=? WHERE id=?', (sdp(body.get('offer')), call['id']))
    elif action == 'call_answer':
        check_peer(peer)
        if not call['offer']:
            raise InteractionError('Arayanın ses bağlantısı henüz hazır değil.', 409)
        if call['callee'] != member or call['status'] != 'ringing' or call['expires'] <= now:
            raise InteractionError('Bu arama artık cevaplanamıyor.', 409)
        answer = sdp(body.get('answer'), call_media(call['offer']))
        db.execute('UPDATE chat_calls SET status=?,answer=?,expires=?,caller_seen=?,callee_seen=? WHERE id=?',
                   ('active', answer, now + CALL_MS, now, now, call['id']))
        return {'ok': True, '_notify': call['id']}
    elif action == 'call_ping':
        check_peer(peer)
        if call_state(call, member, '')['status'] != 'active':
            raise InteractionError('Arama sona erdi.', 409)
        seen = 'caller_seen' if call['caller'] == member else 'callee_seen'
        db.execute(f'UPDATE chat_calls SET {seen}=? WHERE id=?', (now, call['id']))
    else:
        if action == 'call_decline' and (call['callee'] != member or
                                       call['status'] != 'ringing' or call['expires'] <= now):
            raise InteractionError('Bu arama artık reddedilemiyor.', 409)
        state = 'finished' if call['status'] == 'active' else (
            'declined' if call['status'] == 'ringing' and member == call['callee'] else 'ended')
        db.execute('UPDATE chat_calls SET status=?,offer=?,answer=NULL,expires=? WHERE id=?',
                   (state, '', now + RING_MS, call['id']))
        db.execute('DELETE FROM chat_call_candidates WHERE call=?', (call['id'],))
        if call['status'] == 'ringing':
            return {'ok': True, '_notify': call['id']}
    return {'ok': True}
