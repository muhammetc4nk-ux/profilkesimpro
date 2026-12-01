"""Keep the free ProfilX hostname pointed to the router's public IPv4 address."""
import os
import re
import time
from urllib.parse import urlencode
from urllib.request import urlopen


def run():
    hostname = os.environ['PROFILX_DOMAIN'].strip().lower()
    match = re.fullmatch(r'([a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)\.duckdns\.org', hostname)
    token = os.environ['PROFILX_DUCKDNS_TOKEN'].strip()
    if not match or not re.fullmatch(r'[A-Za-z0-9-]{20,128}', token):
        raise SystemExit('PROFILX_DOMAIN veya PROFILX_DUCKDNS_TOKEN geçersiz.')
    query = urlencode({'domains': match[1], 'token': token, 'ip': ''})
    last_ok = None
    while True:
        try:
            with urlopen('https://www.duckdns.org/update?' + query, timeout=15) as response:
                ok = response.read(64).strip() == b'OK'
        except (OSError, ValueError):
            ok = False
        if ok != last_ok:
            print('Duck DNS adresi güncellendi.' if ok else 'Duck DNS güncellenemedi. Bağlantıyı ve ayarları kontrol et.', flush=True)
            last_ok = ok
        time.sleep(300 if ok else 60)


if __name__ == '__main__':
    run()
