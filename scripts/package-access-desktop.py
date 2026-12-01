"""Prepare the authenticated ProfilX desktop editor for the access service."""
from pathlib import Path
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
LOGIN_MUSIC_SECONDS = 24


def package(destination):
    assets = ROOT / 'app/src/main/assets'
    destination.mkdir(parents=True, exist_ok=True)
    editor = (assets / 'ProfilX-Kompozit.html').read_text(encoding='utf-8')
    header = '<header class="header">'
    if editor.count(header) != 1:
        raise ValueError('ProfilX editor header is missing or ambiguous.')
    account = '''
  <style>
    .profilx-account-bar{position:sticky;top:8px;z-index:10;display:flex;justify-content:flex-end;flex-wrap:wrap;gap:8px;margin-bottom:8px;pointer-events:none}
    .profilx-account-bar a{pointer-events:auto;min-height:44px;display:inline-flex;align-items:center;padding:0 14px;border:1px solid #65f0d7;border-radius:8px;background:#143a47;color:#edfaff;font-weight:650;text-decoration:none}
    @media print{.profilx-account-bar{display:none}}
  </style>
  <nav class="profilx-account-bar" aria-label="ProfilX hesabı"><a href="/account">Hesabım</a><a href="/logout">Hesaptan çık</a></nav>
  <script src="/app/ProfilX-Access.js" defer></script>'''
    (destination / 'ProfilX-PC.html').write_text(editor.replace(header, account + '\\n' + header, 1), encoding='utf-8')
    for asset in sorted(assets.iterdir()):
        if asset.is_file() and asset.suffix in ('.js', '.webp'):
            shutil.copyfile(asset, destination / asset.name)
    shutil.copyfile(ROOT / 'access/ProfilX-Access.js', destination / 'ProfilX-Access.js')
    resources = ROOT / 'app/src/main/res'
    shutil.copyfile(resources / 'drawable-nodpi/cannuryapi_access_logo.webp', destination / 'login-logo.webp')
    shutil.copyfile(ROOT / 'access/ProfilX-Login.js', destination / 'login-player.js')
    subprocess.run([
        'ffmpeg', '-v', 'error', '-y', '-ss', '1', '-i', str(resources / 'raw/balcony_seascape.mp4'),
        '-frames:v', '1', '-vf', 'scale=1440:-2', '-quality', '84',
        str(destination / 'login-balcony.webp'),
    ], check=True)
    energy = (resources / 'raw/workshop_energy.bin').read_bytes()
    (destination / 'login-energy.bin').write_bytes(energy[:LOGIN_MUSIC_SECONDS * 20])
    subprocess.run([
        'ffmpeg', '-v', 'error', '-y', '-i', str(resources / 'raw/workshop_track.mp3'),
        '-t', str(LOGIN_MUSIC_SECONDS), '-vn', '-map_metadata', '-1', '-b:a', '96k',
        str(destination / 'login-track.mp3'),
    ], check=True)
    subprocess.run([sys.executable, str(ROOT / 'scripts/package-desktop-ocr.py'), str(destination)], check=True)


if __name__ == '__main__':
    package(Path(sys.argv[1]))
