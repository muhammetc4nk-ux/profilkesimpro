FROM python:3.12-slim
WORKDIR /srv/profilx
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 PROFILX_BIND=0.0.0.0 PROFILX_DATA=/srv/profilx/data
RUN mkdir -p /srv/profilx/data && chown 10001:10001 /srv/profilx/data
RUN pip install --no-cache-dir 'Pillow==13.0.0' tzdata
COPY server.py company_chat.py company-chat.* ./
COPY app ./app
USER 10001:10001
EXPOSE 8787
CMD ["python3", "server.py"]
