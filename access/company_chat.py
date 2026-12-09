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
from urllib.parse import parse_qs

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
    '''CREATE TABLE IF NOT EXISTS chat_company_owners (
       profile TEXT PRIMARY KEY REFERENCES chat_profiles(id) ON DELETE CASCADE,
       company TEXT NOT NULL)''',
    '''CREATE TABLE IF NOT EXISTS chat_trade_roles (
       profile TEXT PRIMARY KEY REFERENCES chat_profiles(id) ON DELETE CASCADE,
       company TEXT NOT NULL, role TEXT NOT NULL)''',
    '''CREATE TABLE IF NOT EXISTS chat_friends (
       first_id TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       second_id TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       requester TEXT NOT NULL, accepted INTEGER NOT NULL DEFAULT 0,
       PRIMARY KEY (first_id, second_id))''',
    '''CREATE INDEX IF NOT EXISTS chat_friends_second ON chat_friends(second_id, first_id)''',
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


def save_profile(db, email, values):
    company, first_name, last_name = values
    existing = db.execute('SELECT company FROM chat_profiles WHERE email=?', (email,)).fetchone()
    if existing and interaction.display_company(existing['company']) == interaction.display_company(company):
        company = existing['company']
    db.execute('''INSERT INTO chat_profiles(email,id,company,first_name,last_name,search_name)
                  VALUES(?,?,?,?,?,?) ON CONFLICT(email) DO UPDATE SET company=excluded.company,
                  first_name=excluded.first_name,last_name=excluded.last_name,search_name=excluded.search_name''',
               (email, uuid.uuid4().hex, company, first_name, last_name, fold(f'{company} {first_name}')))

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


def backfill_directory(db):
    for row in db.execute('''SELECT a.email FROM accounts a
                             LEFT JOIN chat_profiles p ON p.email=a.email WHERE p.email IS NULL''').fetchall():
        add_directory_account(db, row['email'])


def public(row, owner):
    result = {'id': row['id'], 'company': interaction.display_company(row['company']), 'first_name': row['first_name'],
            'has_avatar': bool(row['has_avatar'])}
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


def active_params(app):
    now = int(time.time())
    return app.owner, now, now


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


def room_for(db, app, member, peer):
    if not peer:
        return 'general'
    if peer == member:
        return 'self:' + member
    partner(db, app, peer)
    relation = friendship(db, member, peer)
    if not relation or not relation['accepted']:
        raise ChatError('Özel sohbet için arkadaşlık isteğinin onaylanması gerekiyor.', 403)
    return ':'.join(sorted((member, peer)))


def clear_marker(db, room, member):
    row = db.execute('SELECT cleared FROM chat_history_clears WHERE room=? AND viewer=?',
                     (room, '' if room == 'general' else member)).fetchone()
    return row['cleared'] if row else 0


def clear_history(db, room, member):
    viewer = '' if room == 'general' else member
    stamp = max(interaction.now_ms(), clear_marker(db, room, member) + 1)
    db.execute('''INSERT INTO chat_history_clears VALUES(?,?,?)
                  ON CONFLICT(room,viewer) DO UPDATE SET cleared=excluded.cleared''', (room, viewer, stamp))
    if room == 'general':
        db.execute('''DELETE FROM chat_notices WHERE kind IN ('message','mention','reply') AND subject IN (
                      SELECT id FROM chat_messages WHERE room=? UNION SELECT id FROM chat_backup_messages WHERE room=?)''',
                   (room, room))
        db.execute('DELETE FROM chat_messages WHERE room=?', (room,))
        db.execute('DELETE FROM chat_backup_messages WHERE room=?', (room,))
    return {'ok': True, 'cleared': stamp}


def escape_like(query):
    return query.replace('!', '!!').replace('%', '!%').replace('_', '!_')


def mark_messages_read(request, db, member, body):
    peer = body.get('peer', '')
    ids = body.get('message_ids')
    if (peer != '' and not interaction.valid_id(peer)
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


def general_message_viewers(db, message):
    if not interaction.valid_id(message) or not db.execute(
            '''SELECT m.id FROM chat_messages m LEFT JOIN chat_retractions r ON r.message=m.id
               WHERE m.id=? AND m.room='general' AND r.message IS NULL''', (message,)).fetchone():
        raise ChatError('Mesaj bulunamadı.', 404)
    rows = db.execute('''SELECT p.first_name,p.company FROM chat_message_reads r
                         JOIN chat_profiles p ON p.id=r.reader WHERE r.message=?
                         ORDER BY p.first_name,p.company,p.id''', (message,)).fetchall()
    return {'viewers': [{'first_name': row['first_name'], 'company': interaction.display_company(row['company'])}
                        for row in rows]}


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
                          original.id AS reply_id,original.body AS reply_body,qp.first_name AS reply_author,
                          erased.message AS reply_retracted,seen.message AS seen
                          FROM chat_messages m JOIN chat_profiles p ON p.id=m.author
                          {LOCATION}
                          LEFT JOIN chat_attachments f ON f.message=m.id
                          LEFT JOIN chat_links l ON l.message=m.id
                          LEFT JOIN chat_retractions removed ON removed.message=m.id
                          LEFT JOIN chat_replies reply ON reply.message=m.id
                          LEFT JOIN chat_messages original ON original.id=reply.original AND original.created>?
                          LEFT JOIN chat_profiles qp ON qp.id=original.author
                          LEFT JOIN chat_retractions erased ON erased.message=original.id
                          LEFT JOIN chat_message_reads seen ON seen.message=m.id AND seen.reader=m.recipient
                          WHERE m.room=? AND m.created>?{where} ORDER BY m.created DESC,m.id DESC LIMIT 61''',
                      (cutoff, room, cutoff, *args)).fetchall()
    result = []
    for row in reversed(rows[:60]):
        message = {'id': row['message_id'], 'body': row['body'], 'created': row['created'], 'author': public(row, request.app.owner)}
        if row['retracted']:
            message['retracted'] = True
        elif peer and row['id'] == member and row['seen']:
            message['seen'] = True
        if row['reply_id']:
            message['reply'] = {'id': row['reply_id'], 'author': row['reply_author'],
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
    response = {'cleared': cleared, 'messages': result, 'retracted': [row['message'] for row in retracted],
                'older': len(rows) > 60}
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
    rows = [] if private_only else db.execute(f'''SELECT {PUBLIC_COLUMNS},f.requester,f.accepted,
                          CASE WHEN {CHAT_READY} THEN 1 ELSE 0 END AS chat_available
                          FROM chat_profiles p {LOCATION} {DIRECTORY_ACCESS}
                          LEFT JOIN chat_friends f ON (f.first_id=? AND f.second_id=p.id)
                                                   OR (f.second_id=? AND f.first_id=p.id)
                          WHERE p.id<>? AND p.search_name LIKE ? ESCAPE '!' {listing_condition}
                          ORDER BY p.company,p.first_name,p.id LIMIT 51 OFFSET ?''',
                      (*availability, member, member, member, f'%{search}%',
                       *(availability if mentions_only else ()), offset)).fetchall()
    private_condition = f'WHERE f.accepted=1 AND {CHAT_READY}' if private_only else ''
    friends = [] if mentions_only else db.execute(f'''SELECT {PUBLIC_COLUMNS},f.requester,f.accepted,
                             CASE WHEN {CHAT_READY} THEN 1 ELSE 0 END AS chat_available
                             FROM chat_profiles p {LOCATION} {DIRECTORY_ACCESS}
                             JOIN chat_friends f ON (f.first_id=? AND f.second_id=p.id)
                                                 OR (f.second_id=? AND f.first_id=p.id)
                             {private_condition}
                             ORDER BY f.accepted,p.company,p.first_name,p.id''',
                         (*availability, member, member, *(availability if private_only else ()))).fetchall()

    def item(row):
        status = ('friend' if row['accepted'] else 'sent' if row['requester'] == member
                  else 'received' if row['requester'] else 'none')
        return {**public(row, request.app.owner), 'status': status}

    return {'directory': list(map(item, rows[:50])), 'friends': list(map(item, friends)),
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
    room = room_for(db, app, member, peer)
    after = max(clear_marker(db, room, member), clear_marker(db, room, peer)) if peer else 0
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
            if not replied:
                raise ChatError('Yanıtlanacak mesaj bu sohbette bulunamadı.', 404)
        tags = body.get('mentions', [])
        if not isinstance(tags, list) or len(tags) > 5 or any(not interaction.valid_id(tag) for tag in tags):
            raise ChatError('Bir mesajda en fazla beş kişiden bahsedebilirsin.')
        tagged = []
        for tag in dict.fromkeys(tags):
            if tag == member or (peer and tag != peer):
                raise ChatError('Bu kişiden bu sohbette bahsedemezsin.', 403)
            person = partner(db, request.app, tag)
            if f'@{person["first_name"]}' not in message:
                raise ChatError('Bahsedilen kişiyi mesaj metnine ekle.')
            tagged.append(tag)
        message_id = uuid.uuid4().hex
        db.execute('INSERT INTO chat_messages(id,author,recipient,room,body,created) VALUES(?,?,?,?,?,?)',
                   (message_id, member, peer, room, message, now))
        if original:
            db.execute('INSERT INTO chat_replies VALUES(?,?)', (message_id, original))
        for tag in tagged:
            db.execute('INSERT INTO chat_mentions VALUES(?,?)', (message_id, tag))
            interaction.notice(db, message_id, 'mention', member, tag, now)
        replied_to = replied['author'] if replied else None
        if replied_to and replied_to != member and replied_to not in tagged:
            interaction.notice(db, message_id, 'reply', member, replied_to, now)
        if peer != member and (not peer or (peer not in tagged and peer != replied_to)):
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


def change(request, email, body):
    action = body.get('action')
    if action == 'send':
        return send(request, email, body)
    profile = profile_values(body) if action == 'profile' else None
    avatar = picture(body.get('image')) if action == 'avatar' else None
    with request.app.db(serialize=True) as db:
        if profile:
            save_profile(db, email, profile)
            if 'city' in body or 'district' in body:
                interaction.set_location(db, current(db, email)['id'], interaction.location(body))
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
        if action == 'notification_mute':
            return interaction.set_mute(db, member, body)
        if action in ('general_call_join', 'general_call_leave', 'general_call_ping'):
            return interaction.update_general_call(db, member, body)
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
        if action == 'clear_general':
            if email != request.app.owner:
                raise ChatError('Genel sohbeti yalnızca yönetici temizleyebilir.', 403)
            return clear_history(db, 'general', member)
        if action == 'clear_private':
            peer = body.get('peer')
            if not interaction.valid_id(peer):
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
            if not interaction.valid_id(message_id) or not db.execute(
                    'SELECT 1 FROM chat_messages WHERE id=? AND author=?', (message_id, member)).fetchone():
                raise ChatError('Yalnızca kendi mesajını geri alabilirsin.', 404)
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
            return interaction.update_call(db, member, body, lambda peer: room_for(db, request.app, member, peer))
        elif action == 'remove_attachment':
            message_id = body.get('message_id')
            if not isinstance(message_id, str) or not re.fullmatch('[0-9a-f]{32}', message_id):
                raise ChatError('Ek bulunamadı.', 404)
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


def read(request, email, query):
    with request.app.db() as db:
        own = current(db, email)
        view = query.get('view', ['profile'])[0]
        if view == 'profile':
            return {'profile': {**public(own, request.app.owner), 'last_name': own['last_name']} if own and own['last_name'] else None}
        if not own or not own['last_name']:
            raise ChatError('Önce sohbet profilini tamamla.', 409)
        if view == 'notification_mutes':
            return {'mutes': interaction.mutes(db, own['id'])}
        if view == 'general_call':
            return interaction.general_call_state(db, own['id'])
        if view == 'backup':
            return chat_backup.status(db, own['id'])
        if view == 'public_profile':
            row = partner(db, request.app, query.get('peer', [''])[0], directory=True)
            relation = friendship(db, own['id'], row['id'])
            state = ('friend' if relation and relation['accepted'] else
                     'sent' if relation and relation['requester'] == own['id'] else
                     'received' if relation else 'none')
            result = {'profile': {**public(row, request.app.owner), 'friend': state == 'friend', 'status': state}}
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
                             'profile': public(person, request.app.owner),
                             'candidates': interaction.call_candidates(db, row['id'], other)},
                    'ice': interaction.ice_servers(), 'managed_turn': bool(interaction.turnix_token())}
        if view == 'friend_requests':
            member = own['id']
            pending = db.execute('''SELECT COUNT(*) AS pending FROM chat_friends
                                    WHERE accepted=0 AND requester<>? AND (first_id=? OR second_id=?)''',
                                 (member, member, member)).fetchone()['pending']
            return {'pending': pending}
        if view in ('people', 'private_contacts'):
            return contacts(request, db, own['id'], query, private_only=view == 'private_contacts')
        if view == 'messages':
            return thread(request, db, own['id'], query)
        if view == 'message_viewers':
            return general_message_viewers(db, query.get('message', [''])[0])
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
        chat_push.wake(request.app, notify, broadcast=(action == 'send' and not body.get('peer')) or action == 'general_call_join',
                       call=action.startswith('call_'))
    if warm := result.pop('_warm_ice', None):
        interaction.warm_call_ice(*warm)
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
        data = db.execute('SELECT p.avatar FROM chat_profiles p WHERE p.id=?',
                          (member,)).fetchone()
    if not data or data['avatar'] is None:
        request.reply(404)
    else:
        request.reply(200, bytes(data['avatar']), 'image/jpeg')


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
        if not target:
            request.reply(404)
            return
        if target['recipient'] is not None:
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
