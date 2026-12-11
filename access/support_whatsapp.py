"""Send a consented support transcript using an approved WhatsApp Cloud API template."""

import json
import os
import re
from urllib.request import Request, urlopen

RECIPIENT = '905302668452'
MAX_MESSAGES = 24
MAX_TEXT = 600
CHUNK_SIZE = 550


def settings():
    phone = os.getenv('PROFILX_WHATSAPP_PHONE_ID', '')
    token = os.getenv('PROFILX_WHATSAPP_TOKEN', '')
    template = os.getenv('PROFILX_WHATSAPP_TEMPLATE', '')
    if token and re.fullmatch(r'[0-9]{5,32}', phone) and re.fullmatch(r'[a-z0-9_]{1,128}', template):
        return phone, token, template
    return None


def transcript(messages):
    if not isinstance(messages, list) or not 1 <= len(messages) <= MAX_MESSAGES:
        raise ValueError('Destek konuşması okunamadı.')
    lines = []
    for index, entry in enumerate(messages):
        expected = 'user' if index % 2 == 0 else 'assistant'
        if not isinstance(entry, dict) or entry.get('role') != expected:
            raise ValueError('Destek konuşması okunamadı.')
        text = entry.get('text')
        if not isinstance(text, str) or not 1 <= len(text.strip()) <= MAX_TEXT:
            raise ValueError('Destek mesajı geçersiz.')
        label = 'Kullanıcı' if expected == 'user' else 'Asistan'
        lines.append(f'{label}: {" ".join(text.split())}')
    return ' | '.join(lines)


def deliver(config, name, email, conversation):
    phone, token, template = config
    chunks = [conversation[start:start + CHUNK_SIZE] for start in range(0, len(conversation), CHUNK_SIZE)]
    for index, chunk in enumerate(chunks, 1):
        part = f'[{index}/{len(chunks)}] {chunk}' if len(chunks) > 1 else chunk
        body = {
            'messaging_product': 'whatsapp', 'to': RECIPIENT, 'type': 'template',
            'template': {
                'name': template, 'language': {'code': 'tr'},
                'components': [{'type': 'body', 'parameters': [
                    {'type': 'text', 'text': value}
                    for value in (' '.join(name.split()), email, part)
                ]}],
            },
        }
        request = Request(
            f'https://graph.facebook.com/v23.0/{phone}/messages',
            data=json.dumps(body, ensure_ascii=False).encode(),
            headers={'Authorization': 'Bearer ' + token, 'Content-Type': 'application/json'},
            method='POST',
        )
        with urlopen(request, timeout=6) as response:
            result = json.loads(response.read(65536))
        if not result.get('messages') or not result['messages'][0].get('id'):
            raise ValueError('WhatsApp gönderimi kabul edilmedi.')
