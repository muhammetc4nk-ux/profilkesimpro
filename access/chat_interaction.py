"""Chat replies, notification journal and WebRTC call signaling."""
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
GROUP_LIMIT = 4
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
    '''CREATE TABLE IF NOT EXISTS chat_general_call (
       id TEXT PRIMARY KEY, video INTEGER NOT NULL, expires BIGINT NOT NULL)''',
    '''CREATE TABLE IF NOT EXISTS chat_group_calls (
       call TEXT PRIMARY KEY REFERENCES chat_general_call(id) ON DELETE CASCADE,
       room TEXT NOT NULL REFERENCES chat_groups(id) ON DELETE CASCADE)''',
    '''CREATE INDEX IF NOT EXISTS chat_group_calls_room ON chat_group_calls(room)''',
    '''CREATE TABLE IF NOT EXISTS chat_general_call_members (
       room TEXT NOT NULL REFERENCES chat_general_call(id) ON DELETE CASCADE,
       profile TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       seen BIGINT NOT NULL, PRIMARY KEY(room,profile))''',
    '''CREATE TABLE IF NOT EXISTS chat_general_call_links (
       call TEXT PRIMARY KEY REFERENCES chat_calls(id) ON DELETE CASCADE,
       room TEXT NOT NULL REFERENCES chat_general_call(id) ON DELETE CASCADE)''',
    '''CREATE TABLE IF NOT EXISTS chat_notification_mutes (
       profile TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       scope TEXT NOT NULL, kind TEXT NOT NULL, PRIMARY KEY(profile,scope,kind))''',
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


def block_filter(one, other):
    return f"""NOT EXISTS (SELECT 1 FROM chat_blocks b
        WHERE (b.owner={one} AND b.peer={other}) OR (b.owner={other} AND b.peer={one}))"""


def blocked_pair(db, one, other):
    return db.execute(f'SELECT 1 AS allowed WHERE {block_filter("?", "?")}',
                      (one, other, other, one)).fetchone() is None


def notice(db, subject, kind, sender, recipient, now):
    if recipient and blocked_pair(db, sender, recipient):
        return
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


# Both Android delivery paths use the same category rules. Call-close pushes
# still cancel a ringing notification that was delivered before a setting changed.
def notification_filter(profile, *, close_push=False):
    ringing_only = "AND c.status='ringing'" if close_push else ""
    return f"""AND NOT EXISTS (
        SELECT 1 FROM chat_notification_mutes mute WHERE mute.profile={profile}
        AND ((n.kind='call' {ringing_only} AND mute.scope='private' AND mute.kind='calls')
             OR (n.kind='general_call' AND mute.scope='group' AND mute.kind='calls')
             OR (n.kind IN ('message','mention','reply') AND mute.kind='messages'
                 AND mute.scope=CASE WHEN SUBSTR(m.room,1,6)='group:' THEN 'group' ELSE 'private' END)))"""


def notice_visibility(profile):
    return f'''AND n.recipient IS NOT NULL
        AND {block_filter('n.sender', 'n.recipient')}
        AND (n.kind NOT IN ('message','mention','reply') OR (m.room<>'general' AND
             (SUBSTR(m.room,1,6)<>'group:' OR EXISTS (SELECT 1 FROM chat_group_members gm
                WHERE gm.room=m.room AND gm.profile={profile}))))
        AND (n.kind<>'general_call' OR EXISTS (SELECT 1 FROM chat_group_members gm
                WHERE gm.room=gc.room AND gm.profile={profile}))'''


def mutes(db, member):
    return {f"{row['scope']}_{row['kind']}": True for row in db.execute(
        'SELECT scope,kind FROM chat_notification_mutes WHERE profile=?', (member,)).fetchall()}


def set_mute(db, member, body):
    scope, kind, muted = body.get('scope'), body.get('kind'), body.get('muted')
    if scope not in ('group', 'private') or kind not in ('messages', 'calls') or type(muted) is not bool:
        raise InteractionError('Bildirim ayarı geçersiz.')
    if muted:
        db.execute('INSERT INTO chat_notification_mutes VALUES(?,?,?) ON CONFLICT DO NOTHING',
                   (member, scope, kind))
    else:
        db.execute('DELETE FROM chat_notification_mutes WHERE profile=? AND scope=? AND kind=?',
                   (member, scope, kind))
    return {'mutes': mutes(db, member)}


def active_general_call(db, now, scope):
    return db.execute('''SELECT r.* FROM chat_general_call r JOIN chat_group_calls g ON g.call=r.id
                         WHERE g.room=? AND r.expires>?
                         AND EXISTS (SELECT 1 FROM chat_general_call_members m
                                     WHERE m.room=r.id AND m.seen>?)''',
                      (scope, now, now - HEARTBEAT_MS)).fetchone()


def general_call_state(db, member, scope):
    now = now_ms()
    room = active_general_call(db, now, scope)
    if not room:
        return {'room': None}
    members = db.execute('''SELECT m.profile,p.first_name FROM chat_general_call_members m
                            JOIN chat_profiles p ON p.id=m.profile WHERE m.room=? AND m.seen>?
                            ORDER BY m.profile''', (room['id'], now - HEARTBEAT_MS)).fetchall()
    people = {row['profile']: row['first_name'] for row in members
              if not blocked_pair(db, member, row['profile'])}
    calls = []
    if member in people:
        rows = db.execute('''SELECT c.* FROM chat_calls c JOIN chat_general_call_links l ON l.call=c.id
                             WHERE l.room=? AND (c.caller=? OR c.callee=?)''',
                          (room['id'], member, member)).fetchall()
        for row in rows:
            other = row['callee'] if row['caller'] == member else row['caller']
            if other in people:
                state = call_state(row, member, people[other])
                state['candidates'] = call_candidates(db, row['id'], other)
                calls.append(state)
    return {'room': {'id': room['id'], 'video': bool(room['video']), 'count': len(people),
                     'joined': member in people, 'calls': calls},
            'ice': ice_servers(), 'managed_turn': bool(turnix_token())}


def remove_general_members(db, room, condition, args):
    db.execute(f'''DELETE FROM chat_calls WHERE id IN (
        SELECT link.call FROM chat_general_call_links link
        JOIN chat_calls c ON c.id=link.call
        JOIN chat_general_call_members m ON m.room=link.room AND m.profile IN (c.caller,c.callee)
        WHERE link.room=? AND {condition})''', (room, *args))
    db.execute(f'DELETE FROM chat_general_call_members AS m WHERE room=? AND {condition}', (room, *args))


def update_general_call(db, member, body, scope):
    now = now_ms()
    action = body['action']
    room = active_general_call(db, now, scope)
    room_id = room['id'] if room else None
    if action == 'general_call_leave':
        if room_id and room_id == body.get('room'):
            remove_general_members(db, room_id, 'm.profile=?', (member,))
        return {'ok': True}
    if action == 'general_call_ping':
        if room_id and room_id == body.get('room'):
            db.execute('UPDATE chat_general_call_members SET seen=? WHERE room=? AND profile=? AND seen>?',
                       (now, room_id, member, now - HEARTBEAT_MS))
            for role in ('caller', 'callee'):
                db.execute(f'''UPDATE chat_calls SET {role}_seen=? WHERE {role}=? AND status='active'
                               AND id IN (SELECT call FROM chat_general_call_links WHERE room=?)
                               AND EXISTS (SELECT 1 FROM chat_general_call_members
                                           WHERE room=? AND profile=? AND seen=?)''',
                           (now, member, room_id, room_id, member, now))
        return general_call_state(db, member, scope)
    if body.get('room') and body['room'] != room_id:
        raise InteractionError('Grup araması sona erdi.', 409)
    if not room and type(body.get('video')) is not bool:
        raise InteractionError('Arama türü geçersiz.')
    if db.execute('''SELECT 1 FROM chat_calls c WHERE (c.caller=? OR c.callee=?) AND c.expires>?
                     AND (c.status='ringing' OR (c.status='active' AND c.caller_seen>? AND c.callee_seen>?))
                     AND NOT EXISTS (SELECT 1 FROM chat_general_call_links l WHERE l.call=c.id)''',
                  (member, member, now, now - HEARTBEAT_MS, now - HEARTBEAT_MS)).fetchone():
        raise InteractionError('Önce özel aramanı bitir.', 409)
    if db.execute('''SELECT 1 FROM chat_general_call_members m
                     JOIN chat_general_call r ON r.id=m.room JOIN chat_group_calls g ON g.call=r.id
                     WHERE m.profile=? AND m.seen>? AND r.expires>? AND g.room<>?''',
                  (member, now - HEARTBEAT_MS, now, scope)).fetchone():
        raise InteractionError('Önce diğer grup aramasından ayrıl.', 409)
    if room:
        remove_general_members(db, room_id, 'm.seen<=?', (now - HEARTBEAT_MS,))
    else:
        db.execute('''DELETE FROM chat_calls WHERE id IN (
                      SELECT l.call FROM chat_general_call_links l JOIN chat_general_call r ON r.id=l.room
                      LEFT JOIN chat_group_calls g ON g.call=r.id WHERE g.room=? OR r.expires<=?)''', (scope, now))
        db.execute('DELETE FROM chat_general_call WHERE expires<=? OR id IN (SELECT call FROM chat_group_calls WHERE room=?)',
                   (now, scope))
        room_id = uuid.uuid4().hex
        db.execute('INSERT INTO chat_general_call VALUES(?,?,?)', (room_id, int(body['video']), now + CALL_MS))
        db.execute('INSERT INTO chat_group_calls VALUES(?,?)', (room_id, scope))
    members = [row['profile'] for row in db.execute(
        'SELECT profile FROM chat_general_call_members WHERE room=?', (room_id,)).fetchall()]
    if member not in members:
        if len(members) >= GROUP_LIMIT:
            raise InteractionError(f'Grup araması en fazla {GROUP_LIMIT} kişi alabilir.', 409)
        db.execute('INSERT INTO chat_general_call_members VALUES(?,?,?)', (room_id, member, now))
        for other in members:
            if blocked_pair(db, member, other):
                continue
            call_id = uuid.uuid4().hex
            db.execute('INSERT INTO chat_calls VALUES(?,?,?,?,?,?,?,NULL,?,?)',
                       (call_id, member, other, 'ringing', now, now + RING_MS, '', now, now))
            db.execute('INSERT INTO chat_general_call_links VALUES(?,?)', (call_id, room_id))
    result = general_call_state(db, member, scope)
    if not room:
        for row in db.execute('SELECT profile FROM chat_group_members WHERE room=? AND profile<>?',
                              (scope, member)).fetchall():
            notice(db, room_id, 'general_call', member, row['profile'], now)
        result['_notify'] = room_id
    return result


def general_link(db, call_id):
    return db.execute('SELECT room FROM chat_general_call_links WHERE call=?', (call_id,)).fetchone()


def check_general_link(db, link, member, other):
    now = now_ms()
    room = db.execute('''SELECT r.* FROM chat_general_call r JOIN chat_group_calls g ON g.call=r.id
                         WHERE r.id=? AND r.expires>?''', (link['room'], now)).fetchone()
    if not room or db.execute('''SELECT COUNT(*) AS total
        FROM chat_general_call_members WHERE room=? AND profile IN (?,?) AND seen>?''',
        (link['room'], member, other, now - HEARTBEAT_MS)).fetchone()['total'] != 2:
        raise InteractionError('Grup araması sona erdi.', 409)
    return room


def notices(db, member, since, event=None, *, newest=False):
    now = now_ms()
    constraint = ' AND n.id=?' if event else ''
    order = 'n.created DESC,n.id DESC' if newest else 'n.created,n.id'
    arguments = (max(since, now - NOTICE_MS), member, member, member, member) + ((event,) if event else ())
    delivery = '' if newest else notification_filter('?')
    if not newest:
        delivery += '''
            AND (n.kind<>'general_call' OR EXISTS (
                SELECT 1 FROM chat_general_call r JOIN chat_general_call_members g ON g.room=r.id
                WHERE r.id=n.subject AND r.expires>? AND g.seen>?))'''
        arguments = (*arguments[:5], member, now, now - HEARTBEAT_MS, *arguments[5:])
    rows = db.execute(f'''SELECT n.id,n.subject,n.kind,n.created,n.sender,p.company,p.first_name,
                         m.recipient AS private_peer,m.room AS message_room,gc.room AS group_room,c.status AS call_status,c.expires AS call_expires,
                         a.kind AS attachment_kind,l.message AS has_link,
                         CASE WHEN erased.message IS NULL THEN m.body ELSE NULL END AS preview
                         FROM chat_notices n JOIN chat_profiles p ON p.id=n.sender
                         LEFT JOIN chat_messages m ON m.id=n.subject
                         LEFT JOIN chat_attachments a ON a.message=m.id
                         LEFT JOIN chat_retractions erased ON erased.message=m.id
                         LEFT JOIN chat_links l ON l.message=m.id
                         LEFT JOIN chat_calls c ON c.id=n.subject AND n.kind='call'
                         LEFT JOIN chat_group_calls gc ON gc.call=n.subject AND n.kind='general_call'
                         WHERE n.created>=? AND n.sender<>? AND n.recipient=?
                         AND NOT EXISTS (SELECT 1 FROM chat_history_clears hidden
                             WHERE hidden.room=m.room AND hidden.viewer=? AND m.created<=hidden.cleared)
                         AND NOT EXISTS (SELECT 1 FROM chat_notice_dismissals dismissed
                             WHERE dismissed.viewer=? AND dismissed.notice=n.id)
                         AND (n.kind<>'call' OR c.status IN ('ringing','ended'))
                         {delivery}
                         {constraint} {notice_visibility('n.recipient')} ORDER BY {order} LIMIT 100''', arguments).fetchall()
    return [
        {'id': row['id'], 'kind': row['kind'], 'created': row['created'],
         'company': display_company(row['company']), 'first_name': row['first_name'],
         'peer': (row['group_room'] or row['message_room']
                  if row['group_room'] or (row['message_room'] or '').startswith('group:')
                  else row['sender'] if row['private_peer'] or row['kind'] == 'call' else ''),
         'preview': ' '.join((row['preview'] or '').split())[:180],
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
    if not call or blocked_pair(db, call['caller'], call['callee']):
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
    return db.execute(f'''SELECT * FROM chat_calls WHERE callee=? AND status='ringing' AND expires>?
                         AND NOT EXISTS (SELECT 1 FROM chat_general_call_links l WHERE l.call=chat_calls.id)
                         AND NOT EXISTS (SELECT 1 FROM chat_notification_mutes m
                             WHERE m.profile=callee AND m.scope='private' AND m.kind='calls')
                         AND {block_filter('caller', 'callee')}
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
        if db.execute('''SELECT 1 FROM chat_general_call_members m
                         JOIN chat_general_call r ON r.id=m.room JOIN chat_group_calls g ON g.call=r.id
                         WHERE m.profile IN (?,?) AND m.seen>? AND r.expires>?''',
                      (member, peer, now - HEARTBEAT_MS, now)).fetchone():
            busy = True
        if busy:
            raise InteractionError('Bir arama zaten devam ediyor.', 409)
        call_id = uuid.uuid4().hex
        db.execute('INSERT INTO chat_calls VALUES(?,?,?,?,?,?,?,NULL,?,?)',
                   (call_id, member, peer, 'ringing', now, now + RING_MS, offer, now, now))
        notice(db, call_id, 'call', member, peer, now)
        return {'id': call_id, 'ice': ice_servers(), 'managed_turn': bool(turnix_token()),
                '_notify': call_id, '_warm_ice': ((call_id, member), (call_id, peer))}
    call = call_row(db, member, body.get('id'))
    peer = call['callee'] if call['caller'] == member else call['caller']
    link = general_link(db, call['id'])
    if link:
        room = check_general_link(db, link, member, peer)
        check_peer = lambda other: None
    if action == 'call_candidates':
        check_peer(peer)
        if call_state(call, member, '')['status'] not in ('ringing', 'active'):
            raise InteractionError('Arama sona erdi.', 409)
        save_candidates(db, call['id'], member, body.get('candidates'),
                        max(1, len(call_media(call['offer'] or ''))))
    elif action == 'call_offer':
        check_peer(peer)
        if link and call['caller'] == member and call['offer'] and call['offer'] == body.get('offer'):
            return {'ok': True}
        if call['caller'] != member or call['status'] != 'ringing' or call['expires'] <= now or call['offer']:
            raise InteractionError('Arama bağlantısı artık güncellenemiyor.', 409)
        expected = (['m=audio', 'm=video'] if room['video'] else ['m=audio']) if link else None
        db.execute('UPDATE chat_calls SET offer=? WHERE id=?', (sdp(body.get('offer'), expected), call['id']))
    elif action == 'call_answer':
        check_peer(peer)
        if link and call['callee'] == member and call['answer'] and call['answer'] == body.get('answer'):
            return {'ok': True}
        if not call['offer']:
            raise InteractionError('Arayanın ses bağlantısı henüz hazır değil.', 409)
        if call['callee'] != member or call['status'] != 'ringing' or call['expires'] <= now:
            raise InteractionError('Bu arama artık cevaplanamıyor.', 409)
        answer = sdp(body.get('answer'), call_media(call['offer']))
        db.execute('UPDATE chat_calls SET status=?,answer=?,expires=?,caller_seen=?,callee_seen=? WHERE id=?',
                   ('active', answer, now + CALL_MS, now, now, call['id']))
        return {'ok': True} if link else {'ok': True, '_notify': call['id']}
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
            return {'ok': True} if link else {'ok': True, '_notify': call['id']}
    return {'ok': True}
