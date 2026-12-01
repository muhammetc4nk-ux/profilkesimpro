"""Prepare the authenticated ProfilX desktop editor for the access service."""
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
        raise ValueError('ProfilX editor header is missing or ambiguous.')
    account = '''
  <a href="/account" style="display:inline-block;margin:.5rem;color:#a4e8e1">Hesabım</a>
  <script src="/app/ProfilX-Access.js" defer></script>'''
    (destination / 'ProfilX-PC.html').write_text(editor.replace(header, header + account, 1), encoding='utf-8')
    for asset in sorted(assets.iterdir()):
        if asset.is_file() and asset.suffix in ('.js', '.webp'):
            shutil.copyfile(asset, destination / asset.name)
    shutil.copyfile(ROOT / 'access/ProfilX-Access.js', destination / 'ProfilX-Access.js')
    subprocess.run([sys.executable, str(ROOT / 'scripts/package-desktop-ocr.py'), str(destination)], check=True)


if __name__ == '__main__':
    package(Path(sys.argv[1]))
