"""Authenticated company directory, friendships and chat."""
import base64
import binascii
import io
import json
import re
import time
import unicodedata
import uuid
from pathlib import Path
from urllib.parse import parse_qs

ROOT = Path(__file__).resolve().parent
INTERVAL_MS = 20_000
AVATAR_LIMIT = 1024 * 1024
REQUEST_LIMIT = (4 * AVATAR_LIMIT + 2) // 3 + 4096
PROFILE_FIELDS = (
    ('company', 'Bayi / firma adı', 100, 'organization'),
    ('first_name', 'Ad', 50, 'given-name'),
    ('last_name', 'Soyad', 50, 'family-name'),
)

SCHEMA = (
    '''CREATE TABLE IF NOT EXISTS chat_signup (
       challenge TEXT PRIMARY KEY REFERENCES challenges(id) ON DELETE CASCADE,
       company TEXT NOT NULL, first_name TEXT NOT NULL, last_name TEXT NOT NULL)''',
    '''CREATE TABLE IF NOT EXISTS chat_profiles (
       email TEXT PRIMARY KEY REFERENCES accounts(email) ON DELETE CASCADE,
       id TEXT NOT NULL UNIQUE, company TEXT NOT NULL, first_name TEXT NOT NULL,
       last_name TEXT NOT NULL, search_name TEXT NOT NULL, avatar BYTEA)''',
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
    '''CREATE INDEX IF NOT EXISTS chat_messages_room ON chat_messages(room, created DESC, id DESC)''',
    '''CREATE TABLE IF NOT EXISTS chat_cooldowns (
       id TEXT PRIMARY KEY REFERENCES chat_profiles(id) ON DELETE CASCADE, sent BIGINT NOT NULL)''',
)

PUBLIC_COLUMNS = 'p.id,p.company,p.first_name,CASE WHEN p.avatar IS NULL THEN 0 ELSE 1 END AS has_avatar'
ACTIVE = '''JOIN approvals a ON a.email=p.email
            LEFT JOIN access_plans ap ON ap.email=p.email
            WHERE (p.email=? OR ((ap.starts IS NULL OR ap.starts<=?) AND (ap.ends IS NULL OR ap.ends>?)))'''
AVATAR_DATA = re.compile(r'data:image/(?:jpeg|png|webp);base64,([A-Za-z0-9+/]+={0,2})')
MASKS = re.compile(r'[\u200b-\u200f\u202a-\u202e\u2060-\u206f\ufeff]')
FILTER = re.compile(
    r'\b(?:amk|aq|a q|a m k|o c|amq|orospu\w*|pic(?:ler|in|lik|sin)?|'
    r'siktir\w*|sik(?:eyim|erim|tir|tig\w*|im\w*)|gotveren\w*|'
    r'yarrak\w*|yarak\w*|ibne\w*|amina\s+koy\w*|anan[i]?\s+sik\w*|'
    r'fuck\w*|bitch\w*|motherfucker\w*|asshole\w*|shit\w*|'
    r'serefsiz\w*|kahpe\w*|haysiyetsiz\w*|salak\w*|'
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
    db.execute('''INSERT INTO chat_profiles(email,id,company,first_name,last_name,search_name)
                  VALUES(?,?,?,?,?,?) ON CONFLICT(email) DO UPDATE SET company=excluded.company,
                  first_name=excluded.first_name,last_name=excluded.last_name,search_name=excluded.search_name''',
               (email, uuid.uuid4().hex, company, first_name, last_name, fold(f'{company} {first_name}')))


def public(row):
    return {'id': row['id'], 'company': row['company'], 'first_name': row['first_name'],
            'has_avatar': bool(row['has_avatar'])}


def active_params(app):
    now = int(time.time())
    return app.owner, now, now


def current(db, email):
    return db.execute(f'SELECT {PUBLIC_COLUMNS},p.last_name FROM chat_profiles p WHERE p.email=?',
                      (email,)).fetchone()


def partner(db, app, peer):
    if not isinstance(peer, str) or not re.fullmatch('[0-9a-f]{32}', peer):
        raise ChatError('Firma profili bulunamadı.', 404)
    row = db.execute(f'SELECT {PUBLIC_COLUMNS} FROM chat_profiles p {ACTIVE} AND p.id=?',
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
    partner(db, app, peer)
    relation = friendship(db, member, peer)
    if not relation or not relation['accepted']:
        raise ChatError('Özel sohbet için arkadaşlık isteğinin onaylanması gerekiyor.', 403)
    return ':'.join(sorted((member, peer)))


def cooldown(db, member, now):
    row = db.execute('SELECT sent FROM chat_cooldowns WHERE id=?', (member,)).fetchone()
    return max(0, (row['sent'] + INTERVAL_MS - now + 999) // 1000) if row else 0


def thread(request, db, member, query):
    peer = query.get('peer', [''])[0]
    room = room_for(db, request.app, member, peer)
    before = query.get('before', [''])[0]
    anchor = None
    if re.fullmatch('[0-9a-f]{32}', before):
        anchor = db.execute('SELECT id,created FROM chat_messages WHERE id=? AND room=?',
                            (before, room)).fetchone()
    if before and not anchor:
        raise ChatError('Mesaj bulunamadı.', 404)
    where = ' AND (m.created<? OR (m.created=? AND m.id<?))' if anchor else ''
    args = (anchor['created'], anchor['created'], anchor['id']) if anchor else ()
    rows = db.execute(f'''SELECT m.id AS message_id,m.body,m.created,{PUBLIC_COLUMNS}
                          FROM chat_messages m JOIN chat_profiles p ON p.id=m.author
                          WHERE m.room=?{where} ORDER BY m.created DESC,m.id DESC LIMIT 61''',
                      (room, *args)).fetchall()
    return {'messages': [{'id': row['message_id'], 'body': row['body'], 'created': row['created'],
                          'author': public(row)} for row in reversed(rows[:60])],
            'older': len(rows) > 60, 'retry_after': cooldown(db, member, time.time_ns() // 1_000_000)}


def contacts(request, db, member, query):
    search = fold(query.get('q', [''])[0][:100]).replace('!', '!!').replace('%', '!%').replace('_', '!_')
    rows = db.execute(f'''SELECT {PUBLIC_COLUMNS},f.requester,f.accepted FROM chat_profiles p
                          LEFT JOIN chat_friends f ON (f.first_id=? AND f.second_id=p.id)
                                                   OR (f.second_id=? AND f.first_id=p.id)
                          {ACTIVE} AND p.id<>? AND p.search_name LIKE ? ESCAPE '!'
                          ORDER BY p.company,p.first_name,p.id LIMIT 50''',
                      (member, member, *active_params(request.app), member, f'%{search}%')).fetchall()
    friends = db.execute(f'''SELECT {PUBLIC_COLUMNS},f.requester,f.accepted FROM chat_profiles p
                             JOIN chat_friends f ON (f.first_id=? AND f.second_id=p.id)
                                                 OR (f.second_id=? AND f.first_id=p.id)
                             {ACTIVE} ORDER BY f.accepted,p.company,p.first_name,p.id''',
                         (member, member, *active_params(request.app))).fetchall()

    def item(row):
        status = ('friend' if row['accepted'] else 'sent' if row['requester'] == member
                  else 'received' if row['requester'] else 'none')
        return {**public(row), 'status': status}

    return {'directory': list(map(item, rows)), 'friends': list(map(item, friends))}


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


def change(request, email, body):
    action = body.get('action')
    profile = profile_values(body) if action == 'profile' else None
    avatar = picture(body.get('image')) if action == 'avatar' else None
    message = None
    if action == 'send':
        message = body.get('message')
        if not isinstance(message, str) or not 1 <= len(message.strip()) <= 1000:
            raise ChatError('Mesaj 1–1000 karakter olmalı.')
        message = unicodedata.normalize('NFKC', message.strip())
        if len(message) > 1000 or any(unicodedata.category(c) in ('Cc', 'Cs') and c not in '\n\t'
                                      for c in message):
            raise ChatError('Mesaj geçersiz karakter içeriyor.')
        if blocked(message):
            raise ChatError('Mesaj engellendi. Küfür, siyaset ve cinsel içerik sohbet kurallarına aykırıdır.', 422)

    with request.app.db(serialize=True) as db:
        if profile:
            save_profile(db, email, profile)
            return {'ok': True}
        own = current(db, email)
        if not own:
            raise ChatError('Önce sohbet profilini tamamla.', 409)
        member = own['id']
        if action == 'avatar':
            db.execute('UPDATE chat_profiles SET avatar=? WHERE email=?', (avatar, email))
        elif action == 'send':
            peer = body.get('peer')
            if peer is not None and (not isinstance(peer, str) or not peer):
                raise ChatError('Geçerli bir sohbet seç.')
            room = room_for(db, request.app, member, peer)
            now = time.time_ns() // 1_000_000
            retry = cooldown(db, member, now)
            if retry:
                raise ChatError(f'Yeni mesaj için {retry} saniye bekle.', 429, retry_after=retry)
            db.execute('INSERT INTO chat_messages(id,author,recipient,room,body,created) VALUES(?,?,?,?,?,?)',
                       (uuid.uuid4().hex, member, peer, room, message, now))
            db.execute('''INSERT INTO chat_cooldowns(id,sent) VALUES(?,?)
                          ON CONFLICT(id) DO UPDATE SET sent=excluded.sent''', (member, now))
        elif action in ('request', 'accept', 'decline', 'remove'):
            peer = partner(db, request.app, body.get('peer'))['id']
            if peer == member:
                raise ChatError('Kendi profiline arkadaşlık isteği gönderemezsin.')
            pair = tuple(sorted((member, peer)))
            link = friendship(db, *pair)
            if action == 'request':
                db.execute('''INSERT INTO chat_friends(first_id,second_id,requester) VALUES(?,?,?)
                              ON CONFLICT(first_id,second_id) DO NOTHING''', (*pair, member))
            elif action == 'accept' and link and link['requester'] == peer and not link['accepted']:
                db.execute('UPDATE chat_friends SET accepted=1 WHERE first_id=? AND second_id=?', pair)
            elif action == 'decline' and link and link['requester'] == peer and not link['accepted']:
                db.execute('DELETE FROM chat_friends WHERE first_id=? AND second_id=?', pair)
            elif action == 'remove' and link and (link['accepted'] or link['requester'] == member):
                db.execute('DELETE FROM chat_friends WHERE first_id=? AND second_id=?', pair)
            else:
                raise ChatError('Bu arkadaşlık işlemi artık kullanılamıyor.', 409)
        else:
            raise ChatError('Geçerli bir sohbet işlemi seç.')
    return {'ok': True, **({'retry_after': 20} if action == 'send' else {})}


def read(request, email, query):
    with request.app.db() as db:
        own = current(db, email)
        view = query.get('view', ['profile'])[0]
        if view == 'profile':
            return {'profile': {**public(own), 'last_name': own['last_name']} if own else None}
        if not own:
            raise ChatError('Önce sohbet profilini tamamla.', 409)
        if view == 'people':
            return contacts(request, db, own['id'], query)
        if view == 'messages':
            return thread(request, db, own['id'], query)
        raise ChatError('Geçerli bir sohbet bölümü seç.')


def api(request, email, cookies, query='', *, write=False):
    if write:
        request.close_connection = True
    try:
        if not email:
            raise ChatError('Sohbeti kullanmak için tekrar giriş yap.', 401)
        if write:
            result = change(request, email, read_body(request))
        else:
            result = read(request, email, parse_qs(query, max_num_fields=8))
        status = 200
    except ChatError as error:
        status, result = error.status, {'error': str(error), **error.extra}
    except ValueError:
        status, result = 400, {'error': 'İstek okunamadı.'}
    request.reply(status, json.dumps(result, ensure_ascii=False).encode(),
                  'application/json; charset=utf-8', cookies=cookies)


def avatar(request, email, member):
    if not email:
        request.reply(401)
        return
    with request.app.db() as db:
        own = current(db, email)
        if not own:
            request.reply(403)
            return
        data = db.execute(f'SELECT p.avatar FROM chat_profiles p {ACTIVE} AND p.id=?',
                          (*active_params(request.app), member)).fetchone()
    if not data or data['avatar'] is None:
        request.reply(404)
    else:
        request.reply(200, bytes(data['avatar']), 'image/jpeg')
