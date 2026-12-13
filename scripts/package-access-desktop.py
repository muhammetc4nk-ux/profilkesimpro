"""Prepare the authenticated OptiProfil desktop editor for the access service."""
from pathlib import Path
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]


def package(destination):
    assets = ROOT / 'app/src/main/assets'
    destination.mkdir(parents=True, exist_ok=True)
    editor = (assets / 'ProfilX-Kompozit.html').read_text(encoding='utf-8')
    header = '<header class="header">'
    if editor.count(header) != 1:
        raise ValueError('OptiProfil editor header is missing or ambiguous.')
    editor = editor.replace('<script src="ProfilX-Workshop.js">', '<script src="ProfilX-DesktopCatalog.js"></script>\n<script src="ProfilX-Desktop.js"></script>\n<script src="ProfilX-Workshop.js">', 1)
    subprocess.run([sys.executable, str(ROOT / 'scripts/desktop-catalog.py'),
                    str(destination / 'ProfilX-DesktopCatalog.js')], check=True)
    account = '''
  <nav class="profilx-account-bar" aria-label="OptiProfil hesabı">
    <a href="/chat?view=notices">Bildirimler</a>
    <a href="/chat?view=people">Kişiler</a>
    <a href="/chat">Canlı Sohbet</a>
    <a href="/account">Hesabım</a>
    <a href="/logout">Hesaptan çık</a>
    <div class="workspace-sound" data-opening-music>
      <audio src="/login-assets/track.mp3" preload="auto" data-start-at="48.15" loop></audio>
      <button type="button" data-music-toggle aria-pressed="false">Müziği aç</button>
    </div>
  </nav>
  <script src="/app/ProfilX-Access.js" defer></script>
  <script src="/login-assets/player.js" defer></script>'''
    credit = '''
  <small class="workspace-track-credit">
    <a href="https://ccmixter.org/files/Robbero/48909">This Beat</a> · Robbero ft. Donnie Ozone ·
    <a href="https://creativecommons.org/licenses/by/3.0/">CC BY 3.0</a> · Bas düzenlemesi
  </small>'''
    editor = editor.replace('<title>', '<link rel="stylesheet" href="/app/ProfilX-Web.css">\n<title>', 1)
    editor = editor.replace(header, account + '\n' + header, 1).replace('</main>', credit + '\n</main>', 1)
    (destination / 'ProfilX-PC.html').write_text(editor, encoding='utf-8')
    for asset in sorted(assets.iterdir()):
        if asset.is_file() and asset.suffix in ('.js', '.webp', '.css'):
            shutil.copyfile(asset, destination / asset.name)
    shutil.copyfile(ROOT / 'access/ProfilX-Access.js', destination / 'ProfilX-Access.js')
    resources = ROOT / 'app/src/main/res'
    for shot in ('rail', 'glass', 'terrace'):
        shutil.copyfile(resources / f'drawable-nodpi/intro_{shot}.webp', destination / f'intro-{shot}.webp')
    shutil.copyfile(ROOT / 'access/ProfilX-Login.js', destination / 'login-player.js')
    subprocess.run([
        'ffmpeg', '-v', 'error', '-y', '-ss', '1', '-i', str(resources / 'raw/balcony_seascape.mp4'),
        '-frames:v', '1', '-vf', 'scale=1440:-2', '-quality', '84',
        str(destination / 'login-balcony.webp'),
    ], check=True)
    shutil.copyfile(resources / 'raw/workshop_energy.bin', destination / 'login-energy.bin')
    shutil.copyfile(resources / 'raw/workshop_track.mp3', destination / 'login-track.mp3')
    subprocess.run([sys.executable, str(ROOT / 'scripts/package-desktop-ocr.py'), str(destination)], check=True)


if __name__ == '__main__':
    package(Path(sys.argv[1]))
