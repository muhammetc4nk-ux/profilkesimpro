"""Validate and normalize chat attachments before moderation and storage."""
import base64
import io
import re
import subprocess
import tempfile
import unicodedata
import wave
from dataclasses import dataclass
from pathlib import Path
from urllib.parse import unquote, urlsplit, urlunsplit

MAX_BYTES = 5 * 1024 * 1024
AUDIO_SECONDS = 60
AUDIO_RATE = 16000
EXCLUDED_PDF_KEYS = ('/Annots', '/AA', '/A', '/Thumb', '/Metadata', '/PieceInfo', '/PresSteps')
AUDIO_FORMATS = {'audio/webm': 'matroska', 'audio/ogg': 'ogg', 'audio/wav': 'wav',
                 'audio/mpeg': 'mp3', 'audio/mp4': 'mov', 'audio/x-m4a': 'mov'}
ACCEPTED_IMAGES = ('image/jpeg', 'image/png', 'image/webp')
URL_IN_TEXT = re.compile(r'(?:https?://|\bwww\.)[^\s<>"\']+', re.IGNORECASE)
ADULT_DOMAINS = {'pornhub.com', 'xvideos.com', 'xnxx.com', 'xhamster.com', 'onlyfans.com',
                 'redtube.com', 'youporn.com', 'spankbang.com'}


@dataclass(frozen=True)
class Attachment:
    kind: str
    name: str
    mime: str
    data: bytes


def upload_name(value, extension):
    if not isinstance(value, str) or len(value) > 160:
        raise ValueError('Dosya adı çok uzun veya geçersiz.')
    name = value.rsplit('/', 1)[-1].rsplit('\\', 1)[-1].rsplit('.', 1)[0]
    name = unicodedata.normalize('NFKC', name)
    name = ''.join(c for c in name if c.isalnum() or c in ' _-.()').strip(' .')[:90]
    return (name or 'sohbet-eki') + extension


def save_image(data):
    from PIL import Image, ImageOps
    try:
        source = Image.open(io.BytesIO(data), formats=('JPEG', 'PNG', 'WEBP'))
    except Image.DecompressionBombError:
        raise ValueError('Fotoğraf boyutu sınırı aşıyor.') from None
    with source:
        if source.width * source.height > 20_000_000 or getattr(source, 'n_frames', 1) != 1:
            raise ValueError('Tek kare ve en fazla 20 megapiksel bir fotoğraf seç.')
        photo = ImageOps.exif_transpose(source)
        photo.thumbnail((1800, 1800), Image.Resampling.LANCZOS)
        photo = photo.convert('RGBA')
        clean = Image.new('RGB', photo.size, 'white')
        clean.paste(photo, mask=photo.getchannel('A'))
        output = io.BytesIO()
        clean.save(output, 'JPEG', quality=88)
        return output.getvalue()


STATUS_VIDEO_FORMATS = {'video/mp4': 'mov', 'video/quicktime': 'mov', 'video/webm': 'matroska'}


def status_media(value, blocked):
    if not isinstance(value, dict):
        raise ValueError('Fotoğraf veya video seç.')
    mime = value.get('mime')
    if not isinstance(mime, str) or (mime not in ACCEPTED_IMAGES and mime not in STATUS_VIDEO_FORMATS):
        raise ValueError('JPEG, PNG, WebP, MP4, MOV veya WebM dosyası seç.')
    if mime in ACCEPTED_IMAGES:
        image = attachment(value, blocked)
        return image.mime, image.data
    encoded = value.get('data')
    if not isinstance(encoded, str) or len(encoded) > 4 * ((MAX_BYTES + 2) // 3):
        raise ValueError('Durum videosu en fazla 5 MB olabilir.')
    try:
        data = base64.b64decode(encoded, validate=True)
        if not 0 < len(data) <= MAX_BYTES:
            raise ValueError('Durum videosu en fazla 5 MB olabilir.')
        with tempfile.TemporaryDirectory(prefix='profilx-status-') as directory:
            source = Path(directory) / 'source'
            output = Path(directory) / 'status.mp4'
            source.write_bytes(data)
            subprocess.run(
                ['ffmpeg', '-nostdin', '-loglevel', 'error', '-max_alloc', '32000000',
                 '-threads', '1', '-filter_threads', '1', '-protocol_whitelist', 'file',
                 '-f', STATUS_VIDEO_FORMATS[mime], '-i', str(source),
                 '-map', '0:v:0', '-map', '0:a:0?', '-map_metadata', '-1', '-map_chapters', '-1',
                 '-t', '30', '-vf', "scale='min(720,iw)':'min(720,ih)':force_original_aspect_ratio=decrease:force_divisible_by=2",
                 '-c:v', 'libx264', '-threads', '1', '-preset', 'ultrafast', '-pix_fmt', 'yuv420p',
                 '-maxrate', '850k', '-bufsize', '1700k', '-c:a', 'aac', '-b:a', '80k',
                 '-movflags', '+faststart', '-fs', str(MAX_BYTES), str(output)],
                stderr=subprocess.DEVNULL, timeout=25, check=True,
            )
            video = output.read_bytes()
            if not 0 < len(video) <= MAX_BYTES:
                raise ValueError('İşlenen video 5 MB sınırını aşıyor.')
            return 'video/mp4', video
    except (OSError, subprocess.SubprocessError, UnicodeError) as error:
        raise ValueError('Durum videosu açılamadı veya işlenemedi.') from error


def save_audio(data, mime):
    # M4A can store its index at the end and require seeking back to the audio.
    audio_format = AUDIO_FORMATS[mime]
    source = ['-protocol_whitelist', 'cache,pipe', '-read_ahead_limit', '-1', '-i', 'cache:pipe:0'] \
        if audio_format == 'mov' else ['-protocol_whitelist', 'pipe', '-i', 'pipe:0']
    result = subprocess.run(
        ['ffmpeg', '-nostdin', '-loglevel', 'error',
         '-max_alloc', '24000000', '-threads', '1', '-f', audio_format, *source,
         '-map', '0:a:0', '-vn', '-sn', '-dn', '-map_metadata', '-1',
         '-t', str(AUDIO_SECONDS + 1), '-ar', str(AUDIO_RATE), '-ac', '1',
         '-f', 's16le', 'pipe:1'],
        input=data, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
        timeout=8, check=True,
    )
    pcm = result.stdout
    if not pcm or len(pcm) > AUDIO_SECONDS * AUDIO_RATE * 2:
        raise ValueError(f'En fazla {AUDIO_SECONDS} saniyelik bir ses kaydı seç.')
    output = io.BytesIO()
    with wave.open(output, 'wb') as audio:
        audio.setparams((1, 2, AUDIO_RATE, 0, 'NONE', 'not compressed'))
        audio.writeframes(pcm)
    return output.getvalue()


def save_pdf(data):
    from pypdf import PdfReader, PdfWriter
    from pypdf.errors import PyPdfError

    try:
        if not data.startswith(b'%PDF-'):
            raise ValueError('Geçerli bir PDF belgesi seç.')
        document = PdfReader(io.BytesIO(data), strict=True)
        if document.is_encrypted or not 1 <= len(document.pages) <= 15:
            raise ValueError('Şifresiz ve en fazla 15 sayfalık bir PDF seç.')
        output = io.BytesIO()
        safe = PdfWriter()
        for page in document.pages:
            safe.add_page(page, excluded_keys=EXCLUDED_PDF_KEYS)
        safe.write(output)
        return output.getvalue()
    except (PyPdfError, RecursionError, OverflowError):
        raise ValueError('PDF belgesi okunamadı.') from None


def attachment(value, blocked):
    if not isinstance(value, dict):
        raise ValueError('Geçerli bir ek seç.')
    encoded, media = value.get('data'), value.get('mime')
    if not isinstance(encoded, str) or not isinstance(media, str) or len(encoded) > 4 * ((MAX_BYTES + 2) // 3):
        raise ValueError('Ek dosyası en fazla 5 MB olabilir.')
    try:
        data = base64.b64decode(encoded, validate=True)
    except (ValueError, UnicodeError):
        raise ValueError('Dosya okunamadı.') from None
    if not 0 < len(data) <= MAX_BYTES:
        raise ValueError('Ek dosyası en fazla 5 MB olabilir.')
    try:
        if media in ACCEPTED_IMAGES:
            kind, mime, ext, data = 'image', 'image/jpeg', '.jpg', save_image(data)
        elif media in AUDIO_FORMATS:
            kind, mime, ext, data = 'audio', 'audio/wav', '.wav', save_audio(data, media)
        elif media == 'application/pdf':
            kind, mime, ext, data = 'document', media, '.pdf', save_pdf(data)
        elif media == 'text/plain':
            kind, mime, ext = 'document', media, '.txt'
            if len(data) > 128 * 1024:
                raise ValueError('Metin belgesi en fazla 128 KB olabilir.')
            body = data.decode('utf-8-sig')
            if any(unicodedata.category(c) in ('Cc', 'Cs') and c not in '\r\n\t' for c in body):
                raise ValueError('Geçerli bir UTF-8 metin belgesi seç.')
            if blocked(body):
                raise PermissionError('Belge sohbet kurallarına aykırı.')
            data = body.encode('utf-8')
        else:
            raise ValueError('PDF, TXT, JPEG, PNG, WebP veya desteklenen bir ses kaydı seç.')
    except PermissionError:
        raise
    except (OSError, subprocess.SubprocessError, UnicodeError, SyntaxError):
        raise ValueError('Dosya okunamadı veya desteklenmeyen bir biçimde.') from None
    name = upload_name(value.get('name'), ext)
    if len(data) > MAX_BYTES:
        raise ValueError('İşlenen dosya 5 MB sınırını aşıyor.')
    if blocked(name):
        raise PermissionError('Dosya adı sohbet kurallarına aykırı.')
    return Attachment(kind, name, mime, data)


def link(value, blocked):
    if not isinstance(value, str) or not 1 <= len(value) <= 1000:
        raise ValueError('Geçerli bir HTTPS bağlantısı gir.')
    if any(c.isspace() or unicodedata.category(c).startswith('C') or c == '\\' for c in value):
        raise ValueError('Geçerli bir HTTPS bağlantısı gir.')
    try:
        address = value if re.match(r'^[a-z][a-z0-9+.-]*:', value, re.IGNORECASE) else 'https://' + value
        parts = urlsplit(address)
        host = parts.hostname.encode('idna').decode('ascii') if parts.hostname else ''
        port = parts.port
        if (parts.scheme != 'https' or not host or not re.fullmatch(r'[a-z0-9.-]+', host)
                or '.' not in host or parts.username is not None or parts.password is not None
                or port not in (443, None)):
            raise ValueError('invalid URL')
    except (ValueError, UnicodeError):
        raise ValueError('Geçerli bir HTTPS bağlantısı gir.') from None
    host = host.rstrip('.')
    decoded = address
    for _ in range(2):
        decoded = unquote(decoded)
    if any(host == domain or host.endswith('.' + domain) for domain in ADULT_DOMAINS) or blocked(decoded):
        raise PermissionError('Bağlantı sohbet kurallarına aykırı.')
    return urlunsplit(('https', host, parts.path, parts.query, parts.fragment))
