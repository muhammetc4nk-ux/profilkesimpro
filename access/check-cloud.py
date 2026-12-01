"""Smoke-test the cloud access service against a disposable PostgreSQL database."""
import json
import os
from unittest.mock import MagicMock, patch

from server import Access, send_code

mail = {}
settings = ('https://profilx-ci.example.invalid', 'owner@gmail.com')
database = os.environ['TEST_DATABASE_URL']
app = Access(None, *settings, database_url=database, mailer=mail.__setitem__)
email = 'client@gmail.com'
password = 'profilx-ci-password'
challenge, error = app.register(email, password)
assert challenge, error
assert app.verify(challenge, mail[email])
assert not app.login(email, password, 'device-one')[0]
app.change_access(email, 'approve')
token, error = app.login(email, password, 'device-one')
assert token, error

# Recreating the service must preserve both approval and the device binding.
restarted = Access(None, *settings, database_url=database)
assert restarted.session(token, 'device-one')[0] == email
assert not restarted.login(email, password, 'device-two')[0]
restarted.change_access(email, 'reset')
assert not restarted.session(token, 'device-one')[0]
assert restarted.login(email, password, 'device-two')[0]
assert restarted.rate('ci-rate', 1, 30)
assert not restarted.rate('ci-rate', 1, 30)

response = MagicMock()
response.__enter__.return_value.status = 201
with patch.dict(os.environ, {'PROFILX_BREVO_API_KEY': 'ci-only', 'PROFILX_BREVO_FROM': 'sender@gmail.com'}):
    with patch('server.urlopen', return_value=response) as request:
        send_code(email, '12345678')
        sent = request.call_args.args[0]
        assert sent.get_method() == 'POST'
        assert sent.full_url == 'https://api.brevo.com/v3/smtp/email'
        message = json.loads(sent.data)
        assert message['to'] == [{'email': email}]
        assert '12345678' in message['textContent']

print('PostgreSQL registration, approval, device binding, restart and email payload passed.')
