"""Authenticated company directory, friendships and chat."""
import base64
import binascii
import io
import json
import re
import threading
import time
import unicodedata
import uuid
from pathlib import Path
from urllib.parse import parse_qs, urlencode, urlsplit

import chat_backup
import chat_interaction as interaction
import chat_media
import chat_push

ROOT = Path(__file__).resolve().parent
AVATAR_LIMIT = 1024 * 1024
REQUEST_LIMIT = 4 * ((chat_media.MAX_BYTES + 2) // 3) + 20000
ATTACHMENT_QUOTA = 50 * 1024 * 1024
ATTACHMENT_SLOTS = threading.BoundedSemaphore(2)
PROFILE_FIELDS = (
    ('company', 'Bayi / firma adı', 100, 'organization'),
    ('first_name', 'Ad', 50, 'given-name'),
    ('last_name', 'Soyad', 50, 'family-name'),
)

COMPANY_GROUP = 'group:00000000000000000000000000000001'
STATUS_LIFETIME_MS = 24 * 60 * 60 * 1000

SCHEMA = (
    '''CREATE TABLE IF NOT EXISTS chat_signup (
       challenge TEXT PRIMARY KEY REFERENCES challenges(id) ON DELETE CASCADE,
       company TEXT NOT NULL, first_name TEXT NOT NULL, last_name TEXT NOT NULL)''',
    '''CREATE TABLE IF NOT EXISTS chat_signup_avatars (
       challenge TEXT PRIMARY KEY REFERENCES chat_signup(challenge) ON DELETE CASCADE,
       avatar BYTEA NOT NULL)''',
    '''CREATE TABLE IF NOT EXISTS chat_profiles (
       email TEXT PRIMARY KEY REFERENCES accounts(email) ON DELETE CASCADE,
       id TEXT NOT NULL UNIQUE, company TEXT NOT NULL, first_name TEXT NOT NULL,
       last_name TEXT NOT NULL, search_name TEXT NOT NULL, avatar BYTEA)''',
    '''CREATE TABLE IF NOT EXISTS chat_statuses (
       author TEXT PRIMARY KEY REFERENCES chat_profiles(id) ON DELETE CASCADE,
       body TEXT NOT NULL, created BIGINT NOT NULL)''',
    '''CREATE INDEX IF NOT EXISTS chat_statuses_created ON chat_statuses(created)''',
    '''CREATE TABLE IF NOT EXISTS chat_status_media (
       author TEXT PRIMARY KEY REFERENCES chat_statuses(author) ON DELETE CASCADE,
       id TEXT NOT NULL UNIQUE, mime TEXT NOT NULL, data BYTEA NOT NULL)''',
    '''CREATE TABLE IF NOT EXISTS chat_status_views (
       author TEXT NOT NULL REFERENCES chat_statuses(author) ON DELETE CASCADE,
       viewer TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       viewed BIGINT NOT NULL, PRIMARY KEY(author,viewer))''',
    '''CREATE TABLE IF NOT EXISTS chat_privacy (
       author TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       scope TEXT NOT NULL, mode TEXT NOT NULL, PRIMARY KEY(author,scope))''',
    '''CREATE TABLE IF NOT EXISTS chat_privacy_people (
       author TEXT NOT NULL, scope TEXT NOT NULL,
       viewer TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       PRIMARY KEY(author,scope,viewer),
       FOREIGN KEY(author,scope) REFERENCES chat_privacy(author,scope) ON DELETE CASCADE)''',
    '''CREATE TABLE IF NOT EXISTS chat_call_history_hidden (
       viewer TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       call TEXT NOT NULL, PRIMARY KEY(viewer,call))''',
    '''CREATE TABLE IF NOT EXISTS chat_company_owners (
       profile TEXT PRIMARY KEY REFERENCES chat_profiles(id) ON DELETE CASCADE,
       company TEXT NOT NULL)''',
    '''CREATE TABLE IF NOT EXISTS chat_trade_roles (
       profile TEXT PRIMARY KEY REFERENCES chat_profiles(id) ON DELETE CASCADE,
       company TEXT NOT NULL, role TEXT NOT NULL)''',
    '''CREATE TABLE IF NOT EXISTS chat_blocks (
       owner TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       peer TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE, PRIMARY KEY(owner,peer))''',
    '''CREATE INDEX IF NOT EXISTS chat_blocks_peer ON chat_blocks(peer,owner)''',
    '''CREATE TABLE IF NOT EXISTS chat_message_permissions (
       profile TEXT PRIMARY KEY REFERENCES chat_profiles(id) ON DELETE CASCADE, mode TEXT NOT NULL)''',
    '''CREATE TABLE IF NOT EXISTS chat_business_links (
       profile TEXT PRIMARY KEY REFERENCES chat_profiles(id) ON DELETE CASCADE,
       shop_location TEXT NOT NULL, website TEXT NOT NULL)''',
    '''CREATE TABLE IF NOT EXISTS chat_friends (
       first_id TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       second_id TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       requester TEXT NOT NULL, accepted INTEGER NOT NULL DEFAULT 0,
       PRIMARY KEY (first_id, second_id))''',
    '''CREATE INDEX IF NOT EXISTS chat_friends_second ON chat_friends(second_id, first_id)''',
    '''CREATE TABLE IF NOT EXISTS chat_groups (
       id TEXT PRIMARY KEY, creator TEXT REFERENCES chat_profiles(id) ON DELETE SET NULL,
       name TEXT NOT NULL, avatar BYTEA, updated BIGINT NOT NULL)''',
    '''CREATE TABLE IF NOT EXISTS chat_group_members (
       room TEXT NOT NULL REFERENCES chat_groups(id) ON DELETE CASCADE,
       profile TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       PRIMARY KEY(room, profile))''',
    '''CREATE INDEX IF NOT EXISTS chat_group_members_profile ON chat_group_members(profile, room)''',
    '''CREATE TABLE IF NOT EXISTS chat_messages (
       id TEXT PRIMARY KEY, author TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       recipient TEXT REFERENCES chat_profiles(id) ON DELETE CASCADE,
       room TEXT NOT NULL, body TEXT NOT NULL, created BIGINT NOT NULL)''',
    '''CREATE TABLE IF NOT EXISTS chat_history_clears (
       room TEXT NOT NULL, viewer TEXT NOT NULL, cleared BIGINT NOT NULL, PRIMARY KEY(room, viewer))''',
    '''CREATE INDEX IF NOT EXISTS chat_messages_room ON chat_messages(room, created DESC, id DESC)''',
    '''CREATE TABLE IF NOT EXISTS chat_message_reads (
       message TEXT NOT NULL REFERENCES chat_messages(id) ON DELETE CASCADE,
       reader TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       PRIMARY KEY(message, reader))''',
    '''CREATE TABLE IF NOT EXISTS chat_attachments (
       message TEXT PRIMARY KEY REFERENCES chat_messages(id) ON DELETE CASCADE,
       author TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       kind TEXT NOT NULL, name TEXT NOT NULL, mime TEXT NOT NULL, data BYTEA NOT NULL, size INTEGER NOT NULL)''',
    '''CREATE INDEX IF NOT EXISTS chat_attachments_author ON chat_attachments(author)''',
    '''CREATE TABLE IF NOT EXISTS chat_links (
       message TEXT PRIMARY KEY REFERENCES chat_messages(id) ON DELETE CASCADE, url TEXT NOT NULL)''',
)

TRADE_ROLES = ('Çırak', 'Kalfa', 'Usta', 'Ustabaşı', 'Firma Ortağı', 'Muhasebeci')
PUBLIC_COLUMNS = '''p.id,p.email,p.company,p.first_name,
                    CASE WHEN p.avatar IS NULL THEN 0 ELSE 1 END AS has_avatar,lx.city,lx.district,
                    co.profile AS company_owner,tr.role AS trade_role'''
LOCATION = '''LEFT JOIN chat_locations lx ON lx.profile=p.id
              LEFT JOIN chat_company_owners co ON co.profile=p.id AND co.company=p.company
              LEFT JOIN chat_trade_roles tr ON tr.profile=p.id AND tr.company=p.company'''
DIRECTORY_ACCESS = '''LEFT JOIN approvals a ON a.email=p.email
                      LEFT JOIN access_plans ap ON ap.email=p.email'''
CHAT_READY = '''p.last_name<>'' AND a.email IS NOT NULL
                AND (p.email=? OR ((ap.starts IS NULL OR ap.starts<=?) AND (ap.ends IS NULL OR ap.ends>?)))'''
ACTIVE = f'{DIRECTORY_ACCESS} WHERE {CHAT_READY}'
AVATAR_DATA = re.compile(r'data:image/(?:jpeg|png|webp);base64,([A-Za-z0-9+/]+={0,2})')
MASKS = re.compile(r'[\u200b-\u200f\u202a-\u202e\u2060-\u206f\ufeff]')
FILTER = re.compile(
    r'\b(?:amk|aq|a q|a m k|o c|amq|orospu\w*|pic(?:ler|in|lik|sin)?|'
    r'siktir\w*|sik(?:eyim|erim|tir|tig\w*|im\w*)|gotveren\w*|'
    r'yarrak\w*|yarak\w*|ibne\w*|amina\s+koy\w*|anan[i]?\s+sik\w*|'
    r'fuck\w*|bitch\w*|motherfucker\w*|asshole\w*|shit\w*|'
    r'serefsiz\w*|kahpe\w*|haysiyetsiz\w*|salak\w*|aptal\w*|gerizekali\w*|'
    r'zeka\s+ozurlu\w*|beyinsiz\w*|defol\w*|onursuz\w*|yuzsuz\w*|'
    r'seks\w*|sex\w*|porno\w*|porn\w*|masturbasyon\w*|cinsel\w*|'
    r'ciplak\w*|nudes?|escort\w*|vajina\w*|penis\w*|erotik\w*|orgazm\w*|nsfw|'
    r'siyaset\w*|politik\w*|akp|ak\s+parti|chp|mhp|hdp|'
    r'dem\s+parti|iyi\s+parti|erdogan\w*|kilicdaroglu\w*|'
    r'cumhurbaskan\w*|milletvekil\w*|genel\s+secim\w*|'
    r'iktidar\w*|muhalefet\w*|secim\s+kampanya\w*|sandik\s+sonuclari\w*|'
    r'ozgur\s+ozel|devlet\s+bahceli|siyasi\s+parti\w*|'
    r'(?:oy|partiye)\s+ver\w*|siyasi\w*)\b'
)
MASKED_TERMS = re.compile(
    r'\b(?:a\s*m\s*k|s\s*i\s*k\s*t\s*i\s*r|p\s*o\s*r\s*n\s*o|'
    r's\s*e\s*k\s*s|o\s*r\s*o\s*s\s*p\s*u|c\s*i\s*n\s*s\s*e\s*l|'
    r's\s*i\s*y\s*a\s*s\s*e\s*t|c\s*h\s*p|a\s*k\s*p)\w*\b'
)


class ChatError(ValueError):
    def __init__(self, message, status=400, **extra):
        super().__init__(message)
        self.status = status
        self.extra = extra


def fold(value):
    value = unicodedata.normalize('NFKD', value.casefold()).replace('ı', 'i')
    return ''.join(char for char in value if not unicodedata.combining(char))


def blocked(value):
    original = MASKS.sub('', value).replace('I', 'ı').replace('İ', 'i').lower()
    # Folding dotless ı makes ordinary terms such as "sıkışıyor" indistinguishable.
    if re.search(r'\bsik(?:iş|il)\w*\b', original):
        return True
    clean = fold(original)
    simple = re.sub(r'[^a-z0-9]+', ' ', clean)
    if FILTER.search(simple):
        return True
    obfuscated = re.sub(r'[^a-z]+', ' ', clean.translate(str.maketrans('013457@$', 'oieastas')))
    return bool(FILTER.search(obfuscated) or MASKED_TERMS.search(obfuscated))


def profile_values(data):
    fields = []
    for field, label, size, _ in PROFILE_FIELDS:
        raw = data.get(field)
        value = ' '.join(unicodedata.normalize('NFKC', raw).split()) if isinstance(raw, str) else ''
        if not value or len(value) > size or any(unicodedata.category(char).startswith('C') for char in value):
            raise ChatError(f'{label} alanını en fazla {size} karakterle doldur.')
        fields.append(value)
    return fields


def initialize_company_group(db):
    db.execute('''INSERT INTO chat_groups(id,creator,name,avatar,updated) VALUES(?,NULL,?,NULL,?)
                  ON CONFLICT(id) DO NOTHING''',
               (COMPANY_GROUP, 'Firmalar Arası Sohbet', interaction.now_ms()))
    db.execute('''INSERT INTO chat_group_members(room,profile) SELECT ?,id FROM chat_profiles WHERE 1=1
                  ON CONFLICT(room,profile) DO NOTHING''', (COMPANY_GROUP,))


def join_company_group(db, email):
    db.execute('''INSERT INTO chat_group_members(room,profile)
                  SELECT g.id,p.id FROM chat_groups g CROSS JOIN chat_profiles p WHERE g.id=? AND p.email=?
                  ON CONFLICT(room,profile) DO NOTHING''', (COMPANY_GROUP, email))


def save_profile(db, email, values):
    company, first_name, last_name = values
    existing = db.execute('SELECT company FROM chat_profiles WHERE email=?', (email,)).fetchone()
    if existing and interaction.display_company(existing['company']) == interaction.display_company(company):
        company = existing['company']
    db.execute('''INSERT INTO chat_profiles(email,id,company,first_name,last_name,search_name)
                  VALUES(?,?,?,?,?,?) ON CONFLICT(email) DO UPDATE SET company=excluded.company,
                  first_name=excluded.first_name,last_name=excluded.last_name,search_name=excluded.search_name''',
               (email, uuid.uuid4().hex, company, first_name, last_name, fold(f'{company} {first_name}')))

    join_company_group(db, email)
    db.execute('''DELETE FROM chat_company_owners WHERE company<>? AND profile IN
                  (SELECT id FROM chat_profiles WHERE email=?)''', (company, email))
    db.execute('''DELETE FROM chat_trade_roles WHERE company<>? AND profile IN
                  (SELECT id FROM chat_profiles WHERE email=?)''', (company, email))


def add_directory_account(db, email):
    member = uuid.uuid4().hex
    name = 'Üye ' + member[:8].upper()
    db.execute('''INSERT INTO chat_profiles(email,id,company,first_name,last_name,search_name)
                  VALUES(?,?,?,?,?,?) ON CONFLICT(email) DO NOTHING''',
               (email, member, 'Firma bilgisi eklenmedi', name, '', fold(name)))
    join_company_group(db, email)


def backfill_directory(db):
    for row in db.execute('''SELECT a.email FROM accounts a
                             LEFT JOIN chat_profiles p ON p.email=a.email WHERE p.email IS NULL''').fetchall():
        add_directory_account(db, row['email'])


def public(row, owner, hidden_avatars=()):
    result = {'id': row['id'], 'company': interaction.display_company(row['company']), 'first_name': row['first_name'],
            'has_avatar': bool(row['has_avatar']) and row['id'] not in hidden_avatars}
    if 'chat_available' in row.keys():
        result['chat_available'] = bool(row['chat_available'])
    if row['company_owner']:
        result['company_owner'] = True
    if row['trade_role']:
        result['trade_role'] = row['trade_role']
    if row['email'] == owner:
        result['admin'] = True
    if row['city'] and row['district']:
        result.update(city=row['city'], district=row['district'])
    return result


def business_links(db, profile):
    row = db.execute('SELECT shop_location,website FROM chat_business_links WHERE profile=?', (profile,)).fetchone()
    if not row:
        return {'shop_location': '', 'website': '', 'map_url': ''}
    location = row['shop_location']
    map_url = location if location.startswith('https://') else (
        'https://www.google.com/maps/search/?' + urlencode({'api': 1, 'query': location}) if location else ''
    )
    return {**dict(row), 'map_url': map_url}


def valid_https_link(value):
    if re.search(r'[\s\\\x00-\x1f\x7f]', value):
        raise ChatError('Geçerli bir HTTPS bağlantısı girin.')
    try:
        parsed = urlsplit(value)
        hostname = parsed.hostname
        port = parsed.port
    except ValueError as error:
        raise ChatError('Geçerli bir HTTPS bağlantısı girin.') from error
    if (parsed.scheme != 'https' or not hostname or '.' not in hostname
            or parsed.username is not None or parsed.password is not None
            or port is not None and port != 443):
        raise ChatError('Geçerli bir HTTPS bağlantısı girin.')
    return hostname


def save_business_links(db, profile, body):
    fields = ('shop_location', 'website')
    if not any(field in body for field in fields):
        return
    previous = business_links(db, profile)
    values = []
    for field in fields:
        value = body.get(field, previous[field])
        if not isinstance(value, str) or len(value) > 500 or re.search(r'[\x00-\x1f\x7f]', value):
            raise ChatError('Dükkân konumu ve web sitesi en fazla 500 karakter olabilir.')
        values.append(value.strip())
    location, website = values
    if '://' in location:
        hostname = valid_https_link(location)
        if (hostname not in ('maps.app.goo.gl', 'maps.google.com', 'www.google.com', 'google.com',
                             'maps.apple.com', 'openstreetmap.org', 'www.openstreetmap.org', 'goo.gl')
                or hostname in ('www.google.com', 'google.com', 'goo.gl') and not urlsplit(location).path.startswith('/maps')):
            raise ChatError('Bir harita bağlantısı veya açık dükkân adresi girin.')
    if website:
        website = website if '://' in website else 'https://' + website
        valid_https_link(website)
    db.execute('''INSERT INTO chat_business_links VALUES (?,?,?)
                  ON CONFLICT(profile) DO UPDATE SET shop_location=excluded.shop_location,website=excluded.website''',
               (profile, location, website))


def active_params(app):
    now = int(time.time())
    return app.owner, now, now


ONLINE_SECONDS = 90


def activity(seen, now):
    if seen is None:
        return None
    return {'online': seen > now - ONLINE_SECONDS, 'last_seen': (seen // 60) * 60_000}


def friend_activity(db, viewer, peer, now):
    if viewer == peer or not interaction.valid_id(peer):
        return None
    relation = friendship(db, viewer, peer)
    if not relation or not relation['accepted'] or interaction.blocked_pair(db, viewer, peer):
        return None
    row = db.execute('''SELECT live.seen FROM chat_profiles p JOIN account_activity live ON live.email=p.email
                        WHERE p.id=?''', (peer,)).fetchone()
    return activity(row['seen'], now) if row else None


def current(db, email):
    return db.execute(f'SELECT {PUBLIC_COLUMNS},p.last_name FROM chat_profiles p {LOCATION} WHERE p.email=?',
                      (email,)).fetchone()


def partner(db, app, peer, *, directory=False):
    if not isinstance(peer, str) or not re.fullmatch('[0-9a-f]{32}', peer):
        raise ChatError('Firma profili bulunamadı.', 404)
    if directory:
        row = db.execute(f'''SELECT {PUBLIC_COLUMNS},p.last_name,
                             CASE WHEN {CHAT_READY} THEN 1 ELSE 0 END AS chat_available
                             FROM chat_profiles p {LOCATION} {DIRECTORY_ACCESS} WHERE p.id=?''',
                         (*active_params(app), peer)).fetchone()
    else:
        row = db.execute(f'SELECT {PUBLIC_COLUMNS} FROM chat_profiles p {LOCATION} {ACTIVE} AND p.id=?',
                         (*active_params(app), peer)).fetchone()
    if not row:
        raise ChatError('Firma profili bulunamadı.', 404)
    return row


def friendship(db, one, two):
    return db.execute('SELECT requester,accepted FROM chat_friends WHERE first_id=? AND second_id=?',
                      tuple(sorted((one, two)))).fetchone()


def is_group(room):
    return isinstance(room, str) and re.fullmatch(r'group:[0-9a-f]{32}', room) is not None


def group_access(db, app, member, room, *, manage=False):
    if not is_group(room):
        raise ChatError('Geçerli bir grup seç.')
    row = db.execute('''SELECT g.id,g.creator,g.name,g.updated,
                        CASE WHEN g.avatar IS NULL THEN 0 ELSE 1 END AS has_avatar,
                        CASE WHEN m.profile IS NULL THEN 0 ELSE 1 END AS joined,p.email
                        FROM chat_groups g JOIN chat_profiles p ON p.id=?
                        LEFT JOIN chat_group_members m ON m.room=g.id AND m.profile=p.id
                        WHERE g.id=?''', (member, room)).fetchone()
    if not row or not (row['joined'] or row['email'] == app.owner):
        raise ChatError('Sohbet grubu bulunamadı.', 404)
    if manage and (room == COMPANY_GROUP or not (row['creator'] == member or row['email'] == app.owner)):
        raise ChatError('Grubu yalnızca yöneticileri düzenleyebilir.', 403)
    return row


def group_item(row, member, owner):
    return {'id': row['id'], 'name': row['name'], 'group': True, 'updated': row['updated'],
            'has_avatar': bool(row['has_avatar']), 'community': row['id'] == COMPANY_GROUP,
            'manage': row['id'] != COMPANY_GROUP and (row['creator'] == member or owner),
            'edit_photo': owner or (row['id'] != COMPANY_GROUP and row['creator'] == member)}


def group_details(db, app, member, room):
    group = group_access(db, app, member, room)
    rows = db.execute(f'''SELECT {PUBLIC_COLUMNS} FROM chat_group_members m
                          JOIN chat_profiles p ON p.id=m.profile {LOCATION}
                          WHERE m.room=? ORDER BY p.company,p.first_name,p.id''', (room,)).fetchall()
    hidden = hidden_avatars(db, member)
    return {**group_item(group, member, group['email'] == app.owner),
            'members': [{**public(row, app.owner, hidden), 'creator': row['id'] == group['creator']} for row in rows]}


def change_group(db, app, member, body, avatar):
    action = body['action']
    if action == 'group_photo':
        room = body.get('peer')
        group = group_access(db, app, member, room)
        if 'image' not in body or not group_item(group, member, group['email'] == app.owner)['edit_photo']:
            raise ChatError('Grup fotoğrafını yalnızca yöneticileri değiştirebilir.', 403)
        db.execute('UPDATE chat_groups SET avatar=?,updated=? WHERE id=?',
                   (avatar, interaction.now_ms(), room))
        return {'group': group_details(db, app, member, room)}
    if action in ('group_create', 'group_edit'):
        name = body.get('name')
        if (not isinstance(name, str) or not 1 <= len(name.strip()) <= 80
                or any(unicodedata.category(char) in ('Cc', 'Cs') for char in name)
                or blocked(name)):
            raise ChatError('Geçerli bir grup adı yaz.')
        now = interaction.now_ms()
        if action == 'group_create':
            room = 'group:' + uuid.uuid4().hex
            members = body.get('members')
            if not isinstance(members, list) or not members or not all(map(interaction.valid_id, members)):
                raise ChatError('Gruba en az bir kullanıcı ekle.')
            db.execute('INSERT INTO chat_groups VALUES(?,?,?,?,?)', (room, member, name.strip(), avatar, now))
            db.execute('INSERT INTO chat_group_members VALUES(?,?)', (room, member))
            for target in dict.fromkeys(members):
                add_group_member(db, app, room, target)
        else:
            room = body.get('peer')
            group_access(db, app, member, room, manage=True)
            db.execute('UPDATE chat_groups SET name=?,updated=? WHERE id=?', (name.strip(), now, room))
            if 'image' in body:
                db.execute('UPDATE chat_groups SET avatar=? WHERE id=?', (avatar, room))
    else:
        room = body.get('peer')
        group = group_access(db, app, member, room, manage=True)
        target = body.get('member')
        if not interaction.valid_id(target):
            raise ChatError('Geçerli bir kullanıcı seç.')
        if action == 'group_add':
            add_group_member(db, app, room, target)
        else:
            if target == group['creator'] and group['email'] != app.owner:
                raise ChatError('Grup kurucusunu yalnızca uygulama yöneticisi çıkarabilir.', 403)
            db.execute('DELETE FROM chat_group_members WHERE room=? AND profile=?', (room, target))
            if target == group['creator']:
                db.execute('UPDATE chat_groups SET creator=NULL WHERE id=?', (room,))
            for call in db.execute('SELECT call AS id FROM chat_group_calls WHERE room=?', (room,)).fetchall():
                interaction.remove_general_members(db, call['id'], 'm.profile=?', (target,))
    return {'group': group_details(db, app, member, room)}


def add_group_member(db, app, room, target):
    partner(db, app, target)
    db.execute('INSERT INTO chat_group_members VALUES(?,?) ON CONFLICT(room,profile) DO NOTHING',
               (room, target))


def message_permission(db, profile):
    row = db.execute('SELECT mode FROM chat_message_permissions WHERE profile=?', (profile,)).fetchone()
    return row['mode'] if row else 'friends'


def accepts_message(db, sender, recipient):
    if sender == recipient:
        return True
    if interaction.blocked_pair(db, sender, recipient):
        return False
    relation = friendship(db, sender, recipient)
    return bool(relation and relation['accepted']) or message_permission(db, recipient) == 'everyone'


def room_for(db, app, member, peer, *, sending=False):
    if is_group(peer):
        group_access(db, app, member, peer)
        return peer
    if not peer:
        raise ChatError('Özel bir sohbet seç.', 404)
    if peer == member:
        return 'self:' + member
    partner(db, app, peer)
    if not (accepts_message(db, member, peer) or (not sending and accepts_message(db, peer, member))):
        raise ChatError('Bu kişiyle özel sohbet için arkadaşlık veya mesaj izni gerekiyor.', 403)
    return ':'.join(sorted((member, peer)))


def clear_marker(db, room, member):
    row = db.execute('SELECT cleared FROM chat_history_clears WHERE room=? AND viewer=?',
                     (room, member)).fetchone()
    return row['cleared'] if row else 0


def clear_history(db, room, member):
    stamp = max(interaction.now_ms(), clear_marker(db, room, member) + 1)
    db.execute('''INSERT INTO chat_history_clears VALUES(?,?,?)
                  ON CONFLICT(room,viewer) DO UPDATE SET cleared=excluded.cleared''', (room, member, stamp))
    return {'ok': True, 'cleared': stamp}


def escape_like(query):
    return query.replace('!', '!!').replace('%', '!%').replace('_', '!_')


def mark_messages_read(request, db, member, body):
    peer = body.get('peer', '')
    ids = body.get('message_ids')
    if (not (interaction.valid_id(peer) or is_group(peer))
            or not isinstance(ids, list) or not 1 <= len(ids) <= 60
            or not all(interaction.valid_id(item) for item in ids)):
        raise ChatError('Okunan mesajlar doğrulanamadı.')
    room = room_for(db, request.app, member, peer)
    cutoff = clear_marker(db, room, member) if peer else 0
    placeholders = ','.join('?' for _ in ids)
    db.execute(f'''INSERT INTO chat_message_reads(message,reader)
                   SELECT m.id,? FROM chat_messages m
                   LEFT JOIN chat_retractions removed ON removed.message=m.id
                   WHERE m.room=? AND m.created>? AND m.author<>?
                     AND removed.message IS NULL AND m.id IN ({placeholders})
                   ON CONFLICT(message,reader) DO NOTHING''', (member, room, cutoff, member, *ids))
    return {'ok': True}


def thread(request, db, member, query):
    peer = query.get('peer', [''])[0]
    room = room_for(db, request.app, member, peer)
    cleared = clear_marker(db, room, member)
    cutoff = cleared if peer else 0
    before = query.get('before', [''])[0]
    anchor = None
    if re.fullmatch('[0-9a-f]{32}', before):
        anchor = db.execute('SELECT id,created FROM chat_messages WHERE id=? AND room=? AND created>?',
                            (before, room, cutoff)).fetchone()
    if before and not anchor:
        if cleared:
            return {'messages': [], 'retracted': [], 'older': False, 'cleared': cleared}
        raise ChatError('Mesaj bulunamadı.', 404)
    where = ' AND (m.created<? OR (m.created=? AND m.id<?))' if anchor else ''
    args = (anchor['created'], anchor['created'], anchor['id']) if anchor else ()
    search = query.get('q', [''])[0][:100].strip()
    if search:
        where += " AND removed.message IS NULL AND LOWER(m.body) LIKE LOWER(?) ESCAPE '!'"
        args += (f'%{escape_like(search)}%',)
    rows = db.execute(f'''SELECT m.id AS message_id,m.body,m.created,{PUBLIC_COLUMNS},
                          f.kind AS attachment_kind,f.name AS attachment_name,l.url,removed.message AS retracted,
                          original.id AS reply_id,original.body AS reply_body,qp.first_name AS reply_author,qp.id AS reply_author_id,
                          erased.message AS reply_retracted,seen.message AS seen
                          FROM chat_messages m JOIN chat_profiles p ON p.id=m.author
                          JOIN chat_profiles viewer ON viewer.id=?
                          {LOCATION}
                          LEFT JOIN chat_attachments f ON f.message=m.id
                          LEFT JOIN chat_links l ON l.message=m.id
                          LEFT JOIN chat_retractions removed ON removed.message=m.id
                          LEFT JOIN chat_replies reply ON reply.message=m.id
                          LEFT JOIN chat_messages original ON original.id=reply.original AND original.created>?
                            AND {interaction.block_filter('original.author', 'viewer.id')}
                          LEFT JOIN chat_profiles qp ON qp.id=original.author
                          LEFT JOIN chat_retractions erased ON erased.message=original.id
                          LEFT JOIN chat_message_reads seen ON seen.message=m.id AND seen.reader=m.recipient
                          WHERE m.room=? AND m.created>? AND {interaction.block_filter('m.author', 'viewer.id')}
                          {where} ORDER BY m.created DESC,m.id DESC LIMIT 61''',
                      (member, cutoff, room, cutoff, *args)).fetchall()
    result = []
    hidden = hidden_avatars(db, member)
    for row in reversed(rows[:60]):
        message = {'id': row['message_id'], 'body': row['body'], 'created': row['created'],
                   'author': public(row, request.app.owner, hidden)}
        if row['retracted']:
            message['retracted'] = True
        elif peer and row['id'] == member and row['seen']:
            message['seen'] = True
        if row['reply_id']:
            message['reply'] = {'id': row['reply_id'], 'author': row['reply_author'], 'author_id': row['reply_author_id'],
                                'body': '' if row['reply_retracted'] else row['reply_body'][:140],
                                'retracted': bool(row['reply_retracted'])}
        if row['attachment_kind']:
            message['attachment'] = {'kind': row['attachment_kind'], 'name': row['attachment_name']}
        if row['url']:
            message['link'] = row['url']
        result.append(message)
    retracted = db.execute('''SELECT r.message FROM chat_retractions r JOIN chat_messages m ON m.id=r.message
                              WHERE m.room=? AND m.created>? ORDER BY r.retracted_at DESC,r.message DESC LIMIT 150''',
                           (room, cutoff)).fetchall()
    excluded = db.execute('''SELECT peer AS id FROM chat_blocks WHERE owner=?
                             UNION SELECT owner AS id FROM chat_blocks WHERE peer=?''', (member, member)).fetchall()
    response = {'excluded': [row['id'] for row in excluded], 'cleared': cleared, 'messages': result, 'retracted': [row['message'] for row in retracted],
                'older': len(rows) > 60}
    response['peer_activity'] = friend_activity(db, member, peer, int(time.time()))
    watch = query.get('watch', [''])[0].split(',')
    if peer and len(watch) <= 60 and all(interaction.valid_id(item) for item in watch):
        placeholders = ','.join('?' for _ in watch)
        seen = db.execute(f'''SELECT m.id FROM chat_messages m
                              JOIN chat_message_reads r ON r.message=m.id AND r.reader=m.recipient
                              WHERE m.room=? AND m.author=? AND m.created>? AND m.id IN ({placeholders})''',
                          (room, member, cutoff, *watch)).fetchall()
        response['seen'] = [row['id'] for row in seen]
    return response


def contacts(request, db, member, query, *, private_only=False):
    search = escape_like(fold(query.get('q', [''])[0][:100]))
    raw_offset = query.get('offset', ['0'])[0]
    if not re.fullmatch('[0-9]{1,7}', raw_offset):
        raise ChatError('Kullanıcı listesi okunamadı.')
    offset = int(raw_offset)
    availability = active_params(request.app)
    mentions_only = query.get('mentions') == ['1']
    listing_condition = f'AND {CHAT_READY}' if mentions_only else ''
    rows = [] if private_only else db.execute(f'''SELECT {PUBLIC_COLUMNS},f.requester,f.accepted,live.seen AS last_active,
                          CASE WHEN {CHAT_READY} THEN 1 ELSE 0 END AS chat_available
                          FROM chat_profiles p {LOCATION} {DIRECTORY_ACCESS}
                          LEFT JOIN account_activity live ON live.email=p.email
                          LEFT JOIN chat_friends f ON (f.first_id=? AND f.second_id=p.id)
                                                   OR (f.second_id=? AND f.first_id=p.id)
                          WHERE p.id<>? AND p.search_name LIKE ? ESCAPE '!' {listing_condition}
                          ORDER BY p.company,p.first_name,p.id LIMIT 51 OFFSET ?''',
                      (*availability, member, member, member, f'%{search}%',
                       *(availability if mentions_only else ()), offset)).fetchall()
    private_condition = f'WHERE f.accepted=1 AND {CHAT_READY}' if private_only else ''
    friends = [] if mentions_only else db.execute(f'''SELECT {PUBLIC_COLUMNS},f.requester,f.accepted,live.seen AS last_active,
                             CASE WHEN {CHAT_READY} THEN 1 ELSE 0 END AS chat_available
                             FROM chat_profiles p {LOCATION} {DIRECTORY_ACCESS}
                             LEFT JOIN account_activity live ON live.email=p.email
                             JOIN chat_friends f ON (f.first_id=? AND f.second_id=p.id)
                                                 OR (f.second_id=? AND f.first_id=p.id)
                             {private_condition}
                             ORDER BY f.accepted,p.company,p.first_name,p.id''',
                         (*availability, member, member, *(availability if private_only else ()))).fetchall()

    hidden = hidden_avatars(db, member)

    def item(row):
        status = ('friend' if row['accepted'] else 'sent' if row['requester'] == member
                  else 'received' if row['requester'] else 'none')
        item = {**public(row, request.app.owner, hidden), 'status': status}
        if (not mentions_only and row['accepted'] and row['chat_available'] and row['last_active'] is not None
                and not interaction.blocked_pair(db, member, row['id'])):
            item['activity'] = activity(row['last_active'], availability[1])
        return item

    return {'directory': list(map(item, rows[:50])),
            'friends': [item(row) for row in friends if not interaction.blocked_pair(db, member, row['id'])],
            'next_offset': offset + 50 if len(rows) > 50 else None}


def picture(value):
    if not isinstance(value, str):
        raise ChatError('Geçerli bir profil fotoğrafı seç.')
    if value == '':
        return None
    match = AVATAR_DATA.fullmatch(value)
    if not match:
        raise ChatError('JPEG, PNG veya WebP biçiminde bir fotoğraf seç.')
    from PIL import Image, ImageOps
    try:
        source = base64.b64decode(match[1], validate=True)
        if not 0 < len(source) <= AVATAR_LIMIT:
            raise ValueError('size')
        with Image.open(io.BytesIO(source), formats=('JPEG', 'PNG', 'WEBP')) as image:
            if image.width * image.height > 16_000_000:
                raise ValueError('dimensions')
            photo = ImageOps.exif_transpose(image)
            photo.thumbnail((320, 320), Image.Resampling.LANCZOS)
            output = io.BytesIO()
            clean = Image.new('RGB', photo.size, '#182e3a')
            if 'A' in photo.getbands() or 'transparency' in photo.info:
                photo = photo.convert('RGBA')
                clean.paste(photo, mask=photo.getchannel('A'))
            else:
                clean.paste(photo.convert('RGB'))
            clean.save(output, format='JPEG', quality=86, optimize=True)
            return output.getvalue()
    except (binascii.Error, ValueError, OSError, Image.DecompressionBombError):
        raise ChatError('Fotoğraf açılamadı veya izin verilen boyutu aşıyor.') from None


def read_body(request):
    if request.headers.get('Origin') != request.app.origin:
        raise ChatError('Bu istek kabul edilmedi.', 403)
    try:
        length = int(request.headers.get('Content-Length', '0'))
        if request.headers.get_content_type() != 'application/json' or not 1 <= length <= REQUEST_LIMIT:
            raise ValueError('length or content type')
        body = json.loads(request.rfile.read(length))
        if not isinstance(body, dict):
            raise ValueError('body')
        return body
    except (ValueError, RecursionError):
        raise ChatError('İstek okunamadı.') from None


def sending_room(db, app, email, peer):
    own = current(db, email)
    if not own or not own['last_name']:
        raise ChatError('Önce sohbet profilini tamamla.', 409)
    if peer is not None and (not isinstance(peer, str) or not peer):
        raise ChatError('Geçerli bir sohbet seç.')
    member = own['id']
    room = room_for(db, app, member, peer, sending=True)
    if is_group(room):
        after = db.execute('SELECT MAX(cleared) AS latest FROM chat_history_clears WHERE room=?',
                           (room,)).fetchone()['latest'] or 0
    else:
        after = max(clear_marker(db, room, member), clear_marker(db, room, peer))
    return member, room, max(interaction.now_ms(), after + 1)


def check_storage(db, member, size=1):
    used = db.execute('SELECT COALESCE(SUM(size),0) AS total FROM chat_attachments WHERE author=?',
                      (member,)).fetchone()['total']
    if used + size > ATTACHMENT_QUOTA:
        raise ChatError('50 MB ek kotan doldu. Gönderdiğin bir eki kaldırıp tekrar dene.', 409)


def send(request, email, body):
    message = body.get('message', '')
    if not isinstance(message, str) or len(message.strip()) > 1000:
        raise ChatError('Mesaj en fazla 1000 karakter olabilir.')
    message = unicodedata.normalize('NFKC', message.strip())
    if len(message) > 1000 or any(unicodedata.category(c) in ('Cc', 'Cs') and c not in '\n\t' for c in message):
        raise ChatError('Mesaj geçersiz karakter içeriyor.')
    if blocked(message):
        raise ChatError('Mesaj engellendi. Küfür, hakaret, siyaset ve cinsel içerik yasaktır.', 422)
    file = body.get('attachment')
    url = body.get('link') or None
    if not (message or url or file is not None):
        raise ChatError('Mesaj yaz, bağlantı ekle veya bir dosya seç.')
    try:
        if url is not None:
            url = chat_media.link(url, blocked)
        for candidate in chat_media.URL_IN_TEXT.findall(message):
            chat_media.link(candidate.rstrip('.,!?);]'), blocked)
    except PermissionError as error:
        raise ChatError(str(error), 422) from None
    except ValueError as error:
        raise ChatError(str(error)) from None

    peer = body.get('peer')
    group = is_group(peer)
    prepared = None
    if file is not None:
        with request.app.db() as db:
            member, _, _ = sending_room(db, request.app, email, peer)
            check_storage(db, member)
        if not isinstance(file, dict):
            raise ChatError('Geçerli bir ek seç.')
        if file.get('mime') != 'text/plain' and body.get('review') is not True:
            raise ChatError('Fotoğraf, PDF veya ses kaydı göndermek için içerik denetimini onayla.')
        if not request.app.rate('chat-media:' + member, 3, 60):
            raise ChatError('Bir dakika içinde en fazla üç ek denetlenebilir.', 429)
        if not ATTACHMENT_SLOTS.acquire(blocking=False):
            raise ChatError('Ek işleme şu anda meşgul. Biraz sonra tekrar dene.', 503)
        try:
            prepared = chat_media.attachment(file, blocked)
        except PermissionError as error:
            raise ChatError(str(error), 422) from None
        except ValueError as error:
            raise ChatError(str(error)) from None
        finally:
            ATTACHMENT_SLOTS.release()
        if prepared.mime != 'text/plain':
            verdict = request.app.chat_media_verdict(prepared)
            if verdict == 'blocked':
                raise ChatError('Ek engellendi. Küfür, hakaret, siyaset ve cinsel içerik yasaktır.', 422)
            if verdict != 'allowed':
                raise ChatError('İçerik denetimi tamamlanamadı. Ek gönderilmedi.', 503)
        if request.authenticated()[0] != email:
            raise ChatError('Sohbeti kullanmak için tekrar giriş yap.', 401)

    with request.app.db(serialize=True) as db:
        member, room, now = sending_room(db, request.app, email, peer)
        if prepared:
            check_storage(db, member, len(prepared.data))
        original = body.get('reply_to')
        replied = None
        if original is not None:
            if interaction.valid_id(original):
                cutoff = clear_marker(db, room, member) if peer else 0
                replied = db.execute('SELECT author FROM chat_messages WHERE id=? AND room=? AND created>?',
                                     (original, room, cutoff)).fetchone()
            if not replied or interaction.blocked_pair(db, member, replied['author']):
                raise ChatError('Yanıtlanacak mesaj bu sohbette bulunamadı.', 404)
        tags = body.get('mentions', [])
        if not isinstance(tags, list) or len(tags) > 5 or any(not interaction.valid_id(tag) for tag in tags):
            raise ChatError('Bir mesajda en fazla beş kişiden bahsedebilirsin.')
        tagged = []
        for tag in dict.fromkeys(tags):
            if tag == member or (group and not db.execute(
                    'SELECT 1 FROM chat_group_members WHERE room=? AND profile=?', (room, tag)).fetchone()
                    or not group and tag != peer):
                raise ChatError('Bu kişiden bu sohbette bahsedemezsin.', 403)
            person = partner(db, request.app, tag)
            if f'@{person["first_name"]}' not in message:
                raise ChatError('Bahsedilen kişiyi mesaj metnine ekle.')
            tagged.append(tag)
        message_id = uuid.uuid4().hex
        db.execute('INSERT INTO chat_messages(id,author,recipient,room,body,created) VALUES(?,?,?,?,?,?)',
                   (message_id, member, None if group else peer, room, message, now))
        if original:
            db.execute('INSERT INTO chat_replies VALUES(?,?)', (message_id, original))
        for tag in tagged:
            db.execute('INSERT INTO chat_mentions VALUES(?,?)', (message_id, tag))
            interaction.notice(db, message_id, 'mention', member, tag, now)
        replied_to = replied['author'] if replied else None
        if group and replied_to and not db.execute(
                'SELECT 1 FROM chat_group_members WHERE room=? AND profile=?', (room, replied_to)).fetchone():
            replied_to = None
        if replied_to and replied_to != member and replied_to not in tagged:
            interaction.notice(db, message_id, 'reply', member, replied_to, now)
        if group:
            for row in db.execute('SELECT profile FROM chat_group_members WHERE room=?', (room,)).fetchall():
                recipient = row['profile']
                if recipient not in (member, replied_to) and recipient not in tagged:
                    interaction.notice(db, message_id, 'message', member, recipient, now)
        elif peer != member and peer not in tagged and peer != replied_to:
            interaction.notice(db, message_id, 'message', member, peer, now)
        if prepared:
            db.execute('INSERT INTO chat_attachments VALUES(?,?,?,?,?,?,?)',
                       (message_id, member, prepared.kind, prepared.name,
                        prepared.mime, prepared.data, len(prepared.data)))
        if url:
            db.execute('INSERT INTO chat_links VALUES(?,?)', (message_id, url))
    result = {'ok': True}
    if peer != member:
        result['_notify'] = message_id
    return result


def own_message(db, app, member, message, error):
    row = db.execute('SELECT room FROM chat_messages WHERE id=? AND author=?',
                     (message, member)).fetchone() if interaction.valid_id(message) else None
    if not row or row['room'] == 'general':
        raise ChatError(error, 404)
    if is_group(row['room']):
        group_access(db, app, member, row['room'])


def change(request, email, body):
    action = body.get('action')
    if action == 'send':
        return send(request, email, body)
    profile = profile_values(body) if action == 'profile' else None
    avatar = picture(body['image']) if action in ('avatar', 'group_create', 'group_edit', 'group_photo') and 'image' in body else None
    if action == 'avatar' and 'image' not in body:
        raise ChatError('Geçerli bir profil fotoğrafı seç.')
    media = None
    if action == 'status_publish' and body.get('media') is not None:
        with request.app.db() as db:
            own = current(db, email)
            if not own or not own['last_name']:
                raise ChatError('Önce sohbet profilini tamamla.', 409)
        if not ATTACHMENT_SLOTS.acquire(blocking=False):
            raise ChatError('Dosya işleme şu anda yoğun. Biraz sonra tekrar dene.', 503)
        try:
            media = chat_media.status_media(body['media'], blocked)
        except (ValueError, PermissionError) as error:
            raise ChatError(str(error)) from error
        finally:
            ATTACHMENT_SLOTS.release()
    with request.app.db(serialize=True) as db:
        if profile:
            save_profile(db, email, profile)
            member = current(db, email)['id']
            if 'city' in body or 'district' in body:
                interaction.set_location(db, member, interaction.location(body))
            save_business_links(db, member, body)
            return {'ok': True}
        if action == 'admin_edit_profile':
            if email != request.app.owner:
                raise ChatError('Başka bir hesabın profilini yalnızca yönetici düzenleyebilir.', 403)
            target = partner(db, request.app, body.get('peer'), directory=True)
            save_profile(db, target['email'], profile_values(body))
            return {'ok': True}
        own = current(db, email)
        if not own or not own['last_name']:
            raise ChatError('Önce sohbet profilini tamamla.', 409)
        member = own['id']
        if action in ('block', 'unblock'):
            peer = body.get('peer')
            if not interaction.valid_id(peer) or peer == member:
                raise ChatError('Bir kişi seç.')
            partner(db, request.app, peer, directory=True)
            if action == 'block':
                db.execute('INSERT INTO chat_blocks VALUES(?,?) ON CONFLICT DO NOTHING', (member, peer))
                db.execute('''UPDATE chat_calls SET status='ended',expires=? WHERE status IN ('ringing','active')
                              AND ((caller=? AND callee=?) OR (caller=? AND callee=?))''',
                           (interaction.now_ms(), member, peer, peer, member))
            else:
                db.execute('DELETE FROM chat_blocks WHERE owner=? AND peer=?', (member, peer))
            return {'ok': True}
        if action == 'message_permission':
            mode = body.get('mode')
            if mode not in ('friends', 'everyone'):
                raise ChatError('Geçerli bir mesaj izni seç.')
            db.execute('''INSERT INTO chat_message_permissions VALUES (?,?)
                          ON CONFLICT(profile) DO UPDATE SET mode=excluded.mode''', (member, mode))
            return {'mode': mode}
        if action == 'privacy_save':
            return save_privacy(db, member, body)
        if action == 'status_open':
            return open_status(request, db, member, body)
        if action == 'status_publish':
            raw = body.get('text')
            value = raw.strip() if isinstance(raw, str) else ''
            if (not value and not media) or len(value) > 280 or any(
                    unicodedata.category(char) in ('Cc', 'Cs') and char not in '\n\t' for char in value):
                raise ChatError('Bir fotoğraf veya video seç ya da en fazla 280 karakter yaz.')
            if blocked(value):
                raise ChatError('Durum metni uygun olmayan ifadeler içeriyor.')
            now = interaction.now_ms()
            db.execute('DELETE FROM chat_statuses WHERE created<=?', (now - STATUS_LIFETIME_MS,))
            db.execute('''INSERT INTO chat_statuses(author,body,created) VALUES(?,?,?)
                          ON CONFLICT(author) DO UPDATE SET body=excluded.body,
                          created=CASE WHEN chat_statuses.created>=excluded.created
                                       THEN chat_statuses.created+1 ELSE excluded.created END''',
                       (member, value, now))
            db.execute('DELETE FROM chat_status_views WHERE author=?', (member,))
            db.execute('DELETE FROM chat_status_media WHERE author=?', (member,))
            if media:
                db.execute('INSERT INTO chat_status_media(author,id,mime,data) VALUES(?,?,?,?)',
                           (member, uuid.uuid4().hex, *media))
            return {'ok': True}
        if action == 'call_history_hide':
            call = body.get('id')
            if not interaction.valid_id(call) or not db.execute(
                    '''SELECT 1 FROM chat_calls c WHERE c.id=? AND (c.caller=? OR c.callee=?)
                       AND NOT EXISTS (SELECT 1 FROM chat_general_call_links l WHERE l.call=c.id)''',
                    (call, member, member)).fetchone():
                raise ChatError('Arama kaydı bulunamadı.', 404)
            db.execute('DELETE FROM chat_call_history_hidden WHERE call NOT IN (SELECT id FROM chat_calls)')
            db.execute('INSERT INTO chat_call_history_hidden VALUES(?,?) ON CONFLICT(viewer,call) DO NOTHING',
                       (member, call))
            return {'ok': True}
        if action == 'status_remove':
            db.execute('DELETE FROM chat_statuses WHERE author=?', (member,))
            return {'ok': True}
        if action in ('group_create', 'group_edit', 'group_add', 'group_remove', 'group_photo'):
            return change_group(db, request.app, member, body, avatar)
        if action == 'notification_mute':
            return interaction.set_mute(db, member, body)
        if action in ('general_call_join', 'general_call_leave', 'general_call_ping'):
            scope = body.get('peer')
            group_access(db, request.app, member, scope)
            return interaction.update_general_call(db, member, body, scope)
        if action == 'mark_read':
            return mark_messages_read(request, db, member, body)
        if action == 'dismiss_notice':
            notice_id = body.get('id')
            if not interaction.valid_id(notice_id):
                raise ChatError('Geçerli bir bildirim seç.')
            interaction.dismiss_notices(db, member, notice_id)
            return {'ok': True}
        if action == 'clear_notices':
            interaction.dismiss_notices(db, member)
            return {'ok': True}
        if action == 'backup_create':
            return chat_backup.manual(db, member)
        if action == 'backup_restore':
            return {'restored': chat_backup.restore(db, member), **chat_backup.status(db, member)}
        if action == 'clear_private':
            peer = body.get('peer')
            if not (interaction.valid_id(peer) or is_group(peer)):
                raise ChatError('Geçerli bir özel sohbet seç.')
            return clear_history(db, room_for(db, request.app, member, peer), member)
        if action == 'avatar':
            db.execute('UPDATE chat_profiles SET avatar=? WHERE email=?', (avatar, email))
        elif action == 'push_token':
            if request.headers.get('X-ProfilX-Account') != email:
                raise ChatError('Bildirim hesabı değişti.', 403)
            try:
                chat_push.register(db, request.cookie('device'), member, body.get('token'))
            except ValueError as error:
                raise ChatError(str(error)) from None
            return {'ok': True, 'profile_id': member}
        elif action == 'retract':
            message_id = body.get('message_id')
            own_message(db, request.app, member, message_id, 'Yalnızca kendi mesajını geri alabilirsin.')
            erased_at = interaction.now_ms()
            db.execute('INSERT INTO chat_retractions VALUES(?,?) ON CONFLICT(message) DO NOTHING',
                       (message_id, erased_at))
            chat_backup.retract(db, message_id, erased_at)
            db.execute("UPDATE chat_messages SET body='' WHERE id=?", (message_id,))
            db.execute('DELETE FROM chat_attachments WHERE message=?', (message_id,))
            db.execute('DELETE FROM chat_links WHERE message=?', (message_id,))
            db.execute('DELETE FROM chat_replies WHERE message=?', (message_id,))
            db.execute('DELETE FROM chat_mentions WHERE message=?', (message_id,))
            db.execute('DELETE FROM chat_message_reads WHERE message=?', (message_id,))
            db.execute('DELETE FROM chat_notices WHERE subject=? AND kind<>?', (message_id, 'call'))
        elif action in ('call_start', 'call_offer', 'call_answer', 'call_candidates', 'call_decline', 'call_end', 'call_ping'):
            return interaction.update_call(db, member, body, lambda peer: room_for(db, request.app, member, peer, sending=action == 'call_start'))
        elif action == 'remove_attachment':
            message_id = body.get('message_id')
            own_message(db, request.app, member, message_id, 'Ek bulunamadı.')
            removed = db.execute('DELETE FROM chat_attachments WHERE message=? AND author=?',
                                 (message_id, member)).rowcount
            if not removed:
                raise ChatError('Ek bulunamadı.', 404)
            chat_backup.clear_attachment(db, message_id)
        elif action == 'trade_role':
            if email != request.app.owner:
                raise ChatError('Görev etiketini yalnızca yönetici değiştirebilir.', 403)
            role = body.get('role')
            if role != '' and role not in TRADE_ROLES:
                raise ChatError('Geçerli bir görev etiketi seç.')
            target = partner(db, request.app, body.get('peer'), directory=True)
            if role and not target['chat_available']:
                raise ChatError('Etiket vermek için üyenin aktif bir firma profili olmalı.', 409)
            if role:
                db.execute('''INSERT INTO chat_trade_roles(profile,company,role) VALUES(?,?,?)
                              ON CONFLICT(profile) DO UPDATE SET company=excluded.company,role=excluded.role''',
                           (target['id'], target['company'], role))
            else:
                db.execute('DELETE FROM chat_trade_roles WHERE profile=?', (target['id'],))
        elif action == 'company_owner':
            if email != request.app.owner:
                raise ChatError('Bu rozeti yalnızca yönetici değiştirebilir.', 403)
            enabled = body.get('enabled')
            if not isinstance(enabled, bool):
                raise ChatError('Geçerli bir rozet işlemi seç.')
            target = partner(db, request.app, body.get('peer'), directory=True)
            if enabled and not target['chat_available']:
                raise ChatError('Rozet vermek için üyenin aktif bir firma profili olmalı.', 409)
            if enabled:
                db.execute('''INSERT INTO chat_company_owners VALUES(?,?)
                              ON CONFLICT(profile) DO UPDATE SET company=excluded.company''',
                           (target['id'], target['company']))
                if target['id'] != member and not target['company_owner']:
                    subject = uuid.uuid4().hex
                    interaction.notice(db, subject, 'company_owner', member, target['id'], interaction.now_ms())
                    return {'ok': True, '_notify': subject}
            else:
                db.execute('DELETE FROM chat_company_owners WHERE profile=?', (target['id'],))
        elif action in ('request', 'accept', 'decline', 'remove'):
            peer = partner(db, request.app, body.get('peer'), directory=True)['id']
            if peer == member:
                raise ChatError('Kendi profiline arkadaşlık isteği gönderemezsin.')
            pair = tuple(sorted((member, peer)))
            if action in ('request', 'accept') and interaction.blocked_pair(db, member, peer):
                raise ChatError('Bu işlem yapılamıyor.', 403)
            link = friendship(db, *pair)
            if action == 'request':
                created = db.execute('''INSERT INTO chat_friends(first_id,second_id,requester) VALUES(?,?,?)
                              ON CONFLICT(first_id,second_id) DO NOTHING''', (*pair, member)).rowcount
                if created:
                    subject = uuid.uuid4().hex
                    interaction.notice(db, subject, 'friend_request', member, peer, interaction.now_ms())
                    return {'ok': True, '_notify': subject}
            elif action == 'accept' and link and link['requester'] == peer and not link['accepted']:
                db.execute('UPDATE chat_friends SET accepted=1 WHERE first_id=? AND second_id=?', pair)
                subject = uuid.uuid4().hex
                interaction.notice(db, subject, 'friend_accepted', member, peer, interaction.now_ms())
                return {'ok': True, '_notify': subject}
            elif action == 'decline' and link and link['requester'] == peer and not link['accepted']:
                db.execute('DELETE FROM chat_friends WHERE first_id=? AND second_id=?', pair)
            elif action == 'remove' and link and (link['accepted'] or link['requester'] == member):
                db.execute('DELETE FROM chat_friends WHERE first_id=? AND second_id=?', pair)
            else:
                raise ChatError('Bu arkadaşlık işlemi artık kullanılamıyor.', 409)
        else:
            raise ChatError('Geçerli bir sohbet işlemi seç.')
    return {'ok': True}


PRIVACY_DEFAULTS = {'status': 'friends', 'avatar': 'everyone'}
PRIVACY_MODES = {'status': ('friends', 'except', 'only'),
                 'avatar': ('everyone', 'friends', 'except', 'only', 'nobody')}


def privacy_settings(db, member, scope):
    if scope not in PRIVACY_DEFAULTS:
        raise ChatError('Geçerli bir gizlilik bölümü seç.')
    setting = db.execute('SELECT mode FROM chat_privacy WHERE author=? AND scope=?',
                         (member, scope)).fetchone()
    people = db.execute('''SELECT p.id,p.company,p.first_name FROM chat_privacy_people choice
                           JOIN chat_profiles p ON p.id=choice.viewer
                           WHERE choice.author=? AND choice.scope=? ORDER BY p.company,p.first_name,p.id''',
                        (member, scope)).fetchall()
    return {'mode': setting['mode'] if setting else PRIVACY_DEFAULTS[scope],
            'selected': [{'id': row['id'], 'first_name': row['first_name'],
                          'company': interaction.display_company(row['company'])} for row in people]}


def save_privacy(db, member, body):
    scope, mode, people = body.get('scope'), body.get('mode'), body.get('people')
    if not isinstance(scope, str) or mode not in PRIVACY_MODES.get(scope, ()):
        raise ChatError('Geçerli bir gizlilik seçeneği seç.')
    if not isinstance(people, list) or len(people) > 1000 or not all(map(interaction.valid_id, people)):
        raise ChatError('Kişi seçimi geçersiz.')
    db.execute('''INSERT INTO chat_privacy(author,scope,mode) VALUES(?,?,?)
                  ON CONFLICT(author,scope) DO UPDATE SET mode=excluded.mode''', (member, scope, mode))
    db.execute('DELETE FROM chat_privacy_people WHERE author=? AND scope=?', (member, scope))
    if mode in ('except', 'only'):
        for person in dict.fromkeys(people):
            if person != member:
                db.execute('''INSERT INTO chat_privacy_people(author,scope,viewer)
                              SELECT ?,?,p.id FROM chat_profiles p WHERE p.id=?''', (member, scope, person))
    return {'ok': True}


AVATAR_CHOICE = """LEFT JOIN chat_privacy_people choice ON choice.author=p.id AND choice.scope='avatar'
                                                   AND choice.viewer=viewer.id"""
AVATAR_ALLOWED = """(p.id=viewer.id OR CASE privacy.mode
    WHEN 'nobody' THEN FALSE
    WHEN 'except' THEN choice.viewer IS NULL
    WHEN 'only' THEN choice.viewer IS NOT NULL
    WHEN 'friends' THEN EXISTS (
        SELECT 1 FROM chat_friends f WHERE f.accepted=1 AND
          ((f.first_id=p.id AND f.second_id=viewer.id) OR (f.second_id=p.id AND f.first_id=viewer.id)))
    ELSE TRUE END)"""


def hidden_avatars(db, member):
    rows = db.execute(f'''WITH viewer(id) AS (VALUES (CAST(? AS TEXT)))
                           SELECT p.id FROM chat_privacy privacy JOIN chat_profiles p ON p.id=privacy.author
                           CROSS JOIN viewer {AVATAR_CHOICE}
                           WHERE privacy.scope='avatar' AND p.avatar IS NOT NULL AND NOT {AVATAR_ALLOWED}''',
                      (member,)).fetchall()
    return {row['id'] for row in rows}


STATUS_AUDIENCE = """s.created>? AND (s.author=viewer.id OR (
    EXISTS (SELECT 1 FROM chat_friends f WHERE f.accepted=1 AND
            ((f.first_id=viewer.id AND f.second_id=s.author) OR (f.second_id=viewer.id AND f.first_id=s.author)))
    AND CASE privacy.mode WHEN 'except' THEN choice.viewer IS NULL
                          WHEN 'only' THEN choice.viewer IS NOT NULL ELSE TRUE END))"""
STATUS_SOURCE = f"""FROM chat_statuses s JOIN chat_profiles p ON p.id=s.author CROSS JOIN viewer
    LEFT JOIN chat_status_media media ON media.author=s.author
    LEFT JOIN chat_status_views seen ON seen.author=s.author AND seen.viewer=viewer.id
    LEFT JOIN chat_privacy privacy ON privacy.author=s.author AND privacy.scope='status'
    LEFT JOIN chat_privacy_people choice ON choice.author=s.author AND choice.scope='status'
                                        AND choice.viewer=viewer.id
    {LOCATION} {DIRECTORY_ACCESS}
    WHERE {CHAT_READY} AND {STATUS_AUDIENCE} AND {interaction.block_filter('s.author', 'viewer.id')}"""


def status_rows(request, db, member, author=None, created=None):
    scope = ' AND s.author=? AND s.created=?' if author else ''
    params = (author, created) if author else ()
    return db.execute(f'''WITH viewer(id) AS (VALUES (CAST(? AS TEXT)))
                           SELECT {PUBLIC_COLUMNS},s.body,s.created,media.id AS media_id,media.mime,seen.viewed
                           {STATUS_SOURCE} {scope} ORDER BY s.created DESC,s.author''',
                      (member, *active_params(request.app), interaction.now_ms() - STATUS_LIFETIME_MS,
                       *params)).fetchall()


def status_item(row, owner, hidden):
    return {'author': public(row, owner, hidden), 'created': row['created'],
            'expires': row['created'] + STATUS_LIFETIME_MS,
            'media_kind': row['mime'], 'seen': row['viewed'] is not None}


def statuses(request, db, member):
    hidden = hidden_avatars(db, member)
    return {'statuses': [status_item(row, request.app.owner, hidden)
                         for row in status_rows(request, db, member)]}


def open_status(request, db, member, body):
    author, created = body.get('author'), body.get('created')
    if not interaction.valid_id(author) or type(created) is not int or not 0 < created < 10**14:
        raise ChatError('Durum bulunamadı.', 404)
    if interaction.blocked_pair(db, member, author):
        raise ChatError('Durum bulunamadı.', 404)
    rows = status_rows(request, db, member, author, created)
    if not rows:
        raise ChatError('Bu durum artık görüntülenemiyor.', 404)
    row = rows[0]
    if author != member:
        db.execute('''INSERT INTO chat_status_views(author,viewer,viewed) VALUES(?,?,?)
                      ON CONFLICT(author,viewer) DO NOTHING''', (author, member, interaction.now_ms()))
    return {'status': {**status_item(row, request.app.owner, hidden_avatars(db, member)), 'body': row['body'],
                       'media': {'id': row['media_id'], 'mime': row['mime']} if row['media_id'] else None}}


def status_viewers(db, member, created):
    if not re.fullmatch('[0-9]{1,14}', created):
        raise ChatError('Durum bulunamadı.', 404)
    if not db.execute('SELECT 1 FROM chat_statuses WHERE author=? AND created=? AND created>?',
                      (member, int(created), interaction.now_ms() - STATUS_LIFETIME_MS)).fetchone():
        raise ChatError('Bu durum artık görüntülenemiyor.', 404)
    rows = db.execute('''SELECT p.id,p.company,p.first_name,v.viewed FROM chat_status_views v
                         JOIN chat_profiles p ON p.id=v.viewer WHERE v.author=?
                         ORDER BY v.viewed DESC,p.id''', (member,)).fetchall()
    return {'viewers': [{'id': row['id'], 'company': interaction.display_company(row['company']),
                         'first_name': row['first_name'], 'viewed': row['viewed']} for row in rows]}


def status_media(request, email, media_id):
    row = None
    if email:
        with request.app.db() as db:
            own = current(db, email)
            if own and own['last_name']:
                row = db.execute(f'''WITH viewer(id) AS (VALUES (CAST(? AS TEXT)))
                                     SELECT media.mime,media.data {STATUS_SOURCE}
                                     AND media.id=? AND (s.author=viewer.id OR seen.viewer IS NOT NULL)''',
                                 (own['id'], *active_params(request.app), interaction.now_ms() - STATUS_LIFETIME_MS,
                                  media_id)).fetchone()
    if row is None:
        request.reply(404)
    else:
        request.media_response(bytes(row['data']), row['mime'])


def private_previews(db, member, friends):
    rooms = {'self:' + member: member}
    rooms.update({':'.join(sorted((member, friend['id']))): friend['id'] for friend in friends})
    result = {}
    keys = list(rooms)
    for offset in range(0, len(keys), 200):
        values = ','.join('(CAST(? AS TEXT))' for _ in keys[offset:offset + 200])
        rows = db.execute(f'''WITH rooms(room) AS (VALUES {values})
                             SELECT m.room,m.author,m.created,
                                    CASE WHEN retracted.message IS NULL THEN m.body ELSE '' END AS body,
                                    retracted.message AS retracted,a.kind,l.url
                             FROM rooms r
                             LEFT JOIN chat_history_clears h ON h.room=r.room AND h.viewer=?
                             JOIN chat_messages m ON m.id=(
                               SELECT last.id FROM chat_messages last
                               WHERE last.room=r.room AND last.created>COALESCE(h.cleared,0)
                               ORDER BY last.created DESC,last.id DESC LIMIT 1)
                             LEFT JOIN chat_retractions retracted ON retracted.message=m.id
                             LEFT JOIN chat_attachments a ON a.message=m.id AND retracted.message IS NULL
                             LEFT JOIN chat_links l ON l.message=m.id AND retracted.message IS NULL''',
                          (*keys[offset:offset + 200], member)).fetchall()
        for row in rows:
            result[rooms[row['room']]] = {'text': 'Bu mesaj geri alındı' if row['retracted'] else row['body'][:160],
                                         'attachment': row['kind'], 'link': bool(row['url']),
                                         'own': row['author'] == member, 'created': row['created']}
    return result


def call_history(db, member):
    rows = db.execute(f'''SELECT c.*,p.first_name,p.company FROM chat_calls c
                         JOIN chat_profiles p ON p.id=CASE WHEN c.caller=? THEN c.callee ELSE c.caller END
                         WHERE (c.caller=? OR c.callee=?) AND c.created>?
                         AND NOT EXISTS (SELECT 1 FROM chat_general_call_links l WHERE l.call=c.id)
                         AND {interaction.block_filter('c.caller', 'c.callee')}
                         AND NOT EXISTS (SELECT 1 FROM chat_call_history_hidden h
                                         WHERE h.viewer=? AND h.call=c.id)
                         ORDER BY c.created DESC,c.id DESC LIMIT 100''',
                      (member, member, member, interaction.now_ms() - interaction.NOTICE_MS, member)).fetchall()
    entries = []
    for row in rows:
        state = interaction.call_state(row, member, row['first_name'])
        entries.append({'id': state['id'], 'peer': state['peer'], 'name': state['name'],
                        'company': interaction.display_company(row['company']), 'created': row['created'],
                        'incoming': state['incoming'], 'status': state['status'],
                        'video': state['video'] if row['offer'] else None})
    return {'entries': entries}


def read(request, email, query):
    with request.app.db() as db:
        own = current(db, email)
        view = query.get('view', ['profile'])[0]
        if view == 'profile':
            return {'profile': {**public(own, request.app.owner), **business_links(db, own['id']),
                                'last_name': own['last_name']} if own and own['last_name'] else None}
        if not own or not own['last_name']:
            raise ChatError('Önce sohbet profilini tamamla.', 409)
        if view == 'settings':
            rows = db.execute('''SELECT p.id,p.first_name,p.last_name FROM chat_blocks b
                                 JOIN chat_profiles p ON p.id=b.peer WHERE b.owner=?
                                 ORDER BY p.first_name,p.id''', (own['id'],)).fetchall()
            return {'mode': message_permission(db, own['id']), 'blocked': [dict(row) for row in rows]}
        if view == 'statuses':
            return statuses(request, db, own['id'])
        if view == 'status_viewers':
            return status_viewers(db, own['id'], query.get('created', [''])[0])
        if view == 'privacy':
            return privacy_settings(db, own['id'], query.get('scope', [''])[0])
        if view == 'call_history':
            return call_history(db, own['id'])
        if view == 'notification_mutes':
            return {'mutes': interaction.mutes(db, own['id'])}
        if view == 'general_call':
            scope = query.get('peer', [''])[0]
            group_access(db, request.app, own['id'], scope)
            return interaction.general_call_state(db, own['id'], scope)
        if view == 'group':
            return {'group': group_details(db, request.app, own['id'], query.get('peer', [''])[0])}
        if view == 'backup':
            return chat_backup.status(db, own['id'])
        if view == 'public_profile':
            row = partner(db, request.app, query.get('peer', [''])[0], directory=True)
            relation = friendship(db, own['id'], row['id'])
            state = ('friend' if relation and relation['accepted'] else
                     'sent' if relation and relation['requester'] == own['id'] else
                     'received' if relation else 'none')
            result = {'profile': {**public(row, request.app.owner, hidden_avatars(db, own['id'])),
                                  **business_links(db, row['id']), 'friend': state == 'friend', 'status': state,
                                  'can_message': accepts_message(db, own['id'], row['id']),
                                  'can_read': accepts_message(db, row['id'], own['id']),
                                  'blocked': bool(db.execute('SELECT 1 FROM chat_blocks WHERE owner=? AND peer=?',
                                                             (own['id'], row['id'])).fetchone()),
                                  'unavailable': interaction.blocked_pair(db, own['id'], row['id'])}}
            if row['chat_available'] and state == 'friend' and not result['profile']['unavailable']:
                result['profile']['activity'] = friend_activity(db, own['id'], row['id'], int(time.time()))
            if email == request.app.owner:
                result['editable_profile'] = {field: row[field] for field, *_ in PROFILE_FIELDS}
                result['admin_email'] = row['email']
            return result
        if view == 'notices':
            since = query.get('since', ['0'])[0]
            if not re.fullmatch('[0-9]{1,14}', since):
                raise ChatError('Bildirim zamanı geçersiz.')
            event = query.get('event', [''])[0]
            if event and not interaction.valid_id(event):
                raise ChatError('Bildirim bulunamadı.', 404)
            return {'entries': interaction.notices(db, own['id'], int(since), event or None,
                                                   newest=query.get('recent') == ['1'])}
        if view == 'call_ice':
            member = own['id']
            row = interaction.call_row(db, member, query.get('call', [''])[0])
            other = row['callee'] if row['caller'] == member else row['caller']
            link = interaction.general_link(db, row['id'])
            if link:
                interaction.check_general_link(db, link, member, other)
            else:
                room_for(db, request.app, member, other)
            if interaction.call_state(row, member, '')['status'] != 'ringing':
                raise ChatError('Arama artık bağlanmıyor.', 409)
            return {'_ice': (row['id'], member)}
        if view == 'calls':
            member = own['id']
            call_id = query.get('call', [''])[0]
            row = interaction.call_row(db, member, call_id) if call_id else interaction.incoming_call(db, member)
            if not row or interaction.general_link(db, row['id']):
                return {'call': None, 'ice': interaction.ice_servers()}
            other = row['callee'] if row['caller'] == member else row['caller']
            try:
                person = partner(db, request.app, other)
                room_for(db, request.app, member, other)
            except ChatError:
                return {'call': None}
            return {'call': {**interaction.call_state(row, member, person['first_name']),
                             'profile': public(person, request.app.owner, hidden_avatars(db, member)),
                             'candidates': interaction.call_candidates(db, row['id'], other)},
                    'ice': interaction.ice_servers(), 'managed_turn': bool(interaction.turnix_token())}
        if view == 'friend_requests':
            member = own['id']
            pending = db.execute('''SELECT COUNT(*) AS pending FROM chat_friends
                                    WHERE accepted=0 AND requester<>? AND (first_id=? OR second_id=?)''',
                                 (member, member, member)).fetchone()['pending']
            return {'pending': pending}
        if view in ('people', 'private_contacts'):
            result = contacts(request, db, own['id'], query, private_only=view == 'private_contacts')
            if view == 'private_contacts':
                rows = db.execute('''SELECT g.id,g.creator,g.name,g.updated,
                                     CASE WHEN g.avatar IS NULL THEN 0 ELSE 1 END AS has_avatar
                                     FROM chat_groups g LEFT JOIN chat_group_members m ON m.room=g.id AND m.profile=?
                                     WHERE (m.profile IS NOT NULL OR ?=1)
                                     AND (g.id=? OR LOWER(TRIM(g.name))<>LOWER(?) OR EXISTS
                                          (SELECT 1 FROM chat_messages msg WHERE msg.room=g.id)
                                          OR EXISTS (SELECT 1 FROM chat_backup_messages msg WHERE msg.room=g.id))
                                     ORDER BY CASE WHEN g.id=? THEN 0 ELSE 1 END,g.updated DESC,g.id''',
                                  (own['id'], int(email == request.app.owner), COMPANY_GROUP,
                                   'Firmalar Arası Sohbet', COMPANY_GROUP)).fetchall()
                member = own['id']
                peers = db.execute(f'''WITH viewer(id) AS (VALUES (CAST(? AS TEXT))), recent AS (
                                SELECT CASE WHEN m.author=viewer.id THEN m.recipient ELSE m.author END AS peer,
                                       MAX(m.created) AS latest
                                FROM chat_messages m CROSS JOIN viewer
                                WHERE m.recipient IS NOT NULL AND m.author<>m.recipient
                                      AND (m.author=viewer.id OR m.recipient=viewer.id)
                                GROUP BY 1 ORDER BY latest DESC LIMIT 100)
                              SELECT {PUBLIC_COLUMNS} FROM recent r JOIN chat_profiles p ON p.id=r.peer
                              CROSS JOIN viewer {LOCATION} {DIRECTORY_ACCESS}
                              WHERE {CHAT_READY} AND {interaction.block_filter('p.id', 'viewer.id')}''',
                                   (member, *active_params(request.app))).fetchall()
                friends = result['friends']
                known = {friend['id'] for friend in friends}
                hidden = hidden_avatars(db, member)
                open_inbox = message_permission(db, member) == 'everyone'
                friends.extend(public(row, request.app.owner, hidden) for row in peers if row['id'] not in known
                               and (open_inbox or message_permission(db, row['id']) == 'everyone'))
                result['previews'] = private_previews(db, member, friends)
                result['groups'] = [group_item(row, own['id'], email == request.app.owner) for row in rows]
            return result
        if view == 'messages':
            return thread(request, db, own['id'], query)
        raise ChatError('Geçerli bir sohbet bölümü seç.')


def api(request, email, cookies, query='', *, write=False):
    if write:
        request.close_connection = True
    status, account, notify = 200, None, None
    try:
        if not email:
            raise ChatError('Sohbeti kullanmak için tekrar giriş yap.', 401)
        if write:
            body = read_body(request)
            result = change(request, email, body)
            notify = result.pop('_notify', None)
        else:
            params = parse_qs(query, max_num_fields=8)
            result = read(request, email, params)
            if params.get('view') == ['notices']:
                account = email

    except (ChatError, interaction.InteractionError) as error:
        status, result = error.status, {'error': str(error), **error.extra}
    except ValueError:
        status, result = 400, {'error': 'İstek okunamadı.'}
    if ice_request := result.pop('_ice', None):
        result['ice'] = interaction.call_ice_servers(*ice_request)
    if notify:
        action = body['action']
        chat_push.wake(request.app, notify, broadcast=False,
                       call=action.startswith('call_'))
    for target in result.pop('_warm_ice', ()):
        interaction.warm_call_ice(*target)
    request.reply(status, json.dumps(result, ensure_ascii=False).encode(),
                  'application/json; charset=utf-8', cookies=cookies, account=account)


def avatar(request, email, member):
    if not email:
        request.reply(401)
        return
    with request.app.db() as db:
        own = current(db, email)
        if not own or not own['last_name']:
            request.reply(403)
            return
        data = db.execute(f'''WITH viewer(id) AS (VALUES (CAST(? AS TEXT)))
                               SELECT p.avatar FROM chat_profiles p CROSS JOIN viewer
                               LEFT JOIN chat_privacy privacy ON privacy.author=p.id AND privacy.scope='avatar'
                               {AVATAR_CHOICE}
                               WHERE p.id=? AND {AVATAR_ALLOWED}''', (own['id'], member)).fetchone()
    if not data or data['avatar'] is None:
        request.reply(404)
    else:
        request.reply(200, bytes(data['avatar']), 'image/jpeg')


def group_avatar(request, email, room):
    with request.app.db() as db:
        own = current(db, email) if email else None
        try:
            if not own or not own['last_name']:
                raise ChatError('Sohbet profili bulunamadı.', 404)
            group_access(db, request.app, own['id'], room)
        except ChatError:
            request.reply(404)
            return
        data = db.execute('SELECT avatar FROM chat_groups WHERE id=?', (room,)).fetchone()['avatar']
    if data is None:
        request.reply(404)
    else:
        request.reply(200, bytes(data), 'image/jpeg')


def download(request, email, message_id, force=False):
    if not email:
        request.reply(401)
        return
    with request.app.db() as db:
        own = current(db, email)
        target = db.execute(
            '''SELECT a.name,a.mime,m.author,m.recipient,m.room,m.created FROM chat_messages m
               JOIN chat_attachments a ON a.message=m.id WHERE m.id=?''', (message_id,),
        ).fetchone() if own and own['last_name'] else None
        if not target or interaction.blocked_pair(db, own['id'], target['author']):
            request.reply(404)
            return
        if is_group(target['room']):
            try:
                group_access(db, request.app, own['id'], target['room'])
                if target['created'] <= clear_marker(db, target['room'], own['id']):
                    raise ChatError('Mesaj bulunamadı.', 404)
            except ChatError:
                request.reply(404)
                return
        elif target['recipient'] is None:
            request.reply(404)
            return
        else:
            member = own['id']
            if (member not in (target['author'], target['recipient'])
                    or target['created'] <= clear_marker(db, target['room'], member)):
                request.reply(404)
                return
            peer = target['recipient'] if member == target['author'] else target['author']
            try:
                room_for(db, request.app, member, peer)
            except ChatError:
                request.reply(404)
                return
        payload = db.execute('SELECT data FROM chat_attachments WHERE message=?', (message_id,)).fetchone()
    if not payload:
        request.reply(404)
        return
    name = target['name'] if force or not target['mime'].startswith(('audio/', 'image/')) else None
    data = bytes(payload['data'])
    if not name and target['mime'].startswith('audio/'):
        request.media_response(data, target['mime'])
    else:
        request.reply(200, data, target['mime'], download_name=name)
