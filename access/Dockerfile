FROM python:3.12-slim
WORKDIR /srv/profilx
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 PROFILX_BIND=0.0.0.0 PROFILX_DATA=/srv/profilx/data
RUN mkdir -p /srv/profilx/data && chown 10001:10001 /srv/profilx/data
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg && rm -rf /var/lib/apt/lists/*
RUN pip install --no-cache-dir 'Pillow==13.0.0' 'pypdf==6.21.4' 'google-auth[requests]>=2.40,<3' tzdata
COPY server.py company_stock.py company_chat.py chat_media.py chat_interaction.py chat_backup.py chat_push.py company-chat.* company-call.js support.js support.css support_whatsapp.py ./
COPY app ./app
USER 10001:10001
EXPOSE 8787
CMD ["python3", "server.py"]
