FROM node:22-bookworm-slim AS desktop
WORKDIR /build
RUN apt-get update \
    && apt-get install -y --no-install-recommends python3 ffmpeg \
    && rm -rf /var/lib/apt/lists/*
COPY app/src/main/assets/ ./app/src/main/assets/
COPY scripts/package-access-desktop.py scripts/package-desktop-ocr.py scripts/desktop-catalog.py ./scripts/
COPY app/src/main/java/com/profilkesim/pro/MainActivity.java app/src/main/java/com/profilkesim/pro/TemaCatalog.java app/src/main/java/com/profilkesim/pro/TamBalkon.java app/src/main/java/com/profilkesim/pro/UsageGuide.java ./app/src/main/java/com/profilkesim/pro/
COPY app/build.gradle ./app/build.gradle
COPY access/ProfilX-Access.js access/ProfilX-Login.js ./access/
COPY app/src/main/res/drawable-nodpi/intro_*.webp app/src/main/res/drawable-nodpi/profilx_launcher.png ./app/src/main/res/drawable-nodpi/
COPY app/src/main/res/raw/workshop_track.mp3 app/src/main/res/raw/workshop_energy.bin app/src/main/res/raw/balcony_seascape.mp4 ./app/src/main/res/raw/
RUN python3 scripts/package-access-desktop.py /build/desktop \
    && python3 scripts/desktop-catalog.py --dealer-verifier /build/desktop-dealer.sha256 \
    && python3 scripts/desktop-catalog.py --dealer-catalog /build/desktop-dealer.json

FROM python:3.12-slim-bookworm
WORKDIR /srv/profilx
ENV PYTHONDONTWRITEBYTECODE=1 \
    HOME=/srv/profilx \
    PYTHONUNBUFFERED=1 \
    OPENBLAS_NUM_THREADS=1 \
    PROFILX_BIND=0.0.0.0 \
    PROFILX_DATA=/var/data/profilx
COPY access/server.py access/company_stock.py access/company_chat.py access/chat_media.py access/chat_interaction.py access/chat_backup.py access/chat_push.py access/company-chat.* access/company-call.js access/support.js access/support.css access/support_whatsapp.py access/desktop_server.py access/handwritten_lengths.py access/handwritten_digits.npz .
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg && rm -rf /var/lib/apt/lists/*
RUN pip install --no-cache-dir 'psycopg[binary]==3.2.13' 'numpy==2.3.5' 'Pillow==13.0.0' 'pypdf==6.21.4' 'google-auth[requests]>=2.40,<3' tzdata
COPY --from=desktop /build/desktop ./app
COPY --from=desktop /build/app/src/main/res/drawable-nodpi/profilx_launcher.png ./app/profilx-launcher.png
COPY --from=desktop /build/desktop-dealer.sha256 /build/desktop-dealer.json ./
EXPOSE 8787
# The host may attach a root-owned disk. Start the Python process without root privileges.
CMD ["sh", "-ec", "install -d -m 0700 -o 10001 -g 10001 \"$PROFILX_DATA\"; exec setpriv --reuid=10001 --regid=10001 --clear-groups python3 desktop_server.py"]
