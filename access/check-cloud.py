"""Smoke-test the cloud access service against a disposable PostgreSQL database."""
import http.client
import json
import os
import threading
from unittest.mock import MagicMock, patch
from urllib.error import HTTPError

from server import Access, REGISTRATION_NOTICE_VERSION, SESSION_SECONDS, build_server, digest, scan_auto_photo, scan_cut_photo, scan_drawing_cuts, send_code, timestamp, validate_drawing_output

mail = {}
notices = []
settings = ('https://profilx-ci.example.invalid', 'owner@gmail.com')
database = os.environ['TEST_DATABASE_URL']
app = Access(None, *settings, database_url=database, mailer=mail.__setitem__,
             registration_notifier=lambda *notice: notices.append(notice))
email = 'client@gmail.com'
password = 'Profilx-ci-password1'
challenge, error = app.register(email, password, notice_version=REGISTRATION_NOTICE_VERSION,
                                profile=('Cam Atölyesi', 'Deniz', 'ÖzelSoyad'))
assert challenge, error
assert app.verify(challenge, mail[email])
assert notices[0][:2] == (settings[1], email)
assert not app.login(email, password, 'device-one')[0]
app.change_access(email, 'approve')
owner = settings[1]
owner_challenge, error = app.register(owner, password, notice_version=REGISTRATION_NOTICE_VERSION)
assert owner_challenge, error
assert app.verify(owner_challenge, mail[owner])
legacy_device = 'l' * 43
legacy_token = 't' * 43
with app.db() as db:
    db.execute('UPDATE accounts SET device=? WHERE email=?', (digest(legacy_device), owner))
    db.execute('INSERT INTO sessions VALUES (?,?,?,?)',
               (digest(legacy_token), owner, digest(legacy_device), timestamp() + SESSION_SECONDS))
owner_device = 'o' * 43
owner_token, error = app.login(owner, password, owner_device)
assert owner_token, error
second_owner_device = 'p' * 43
second_owner_token, error = app.login(owner, password, second_owner_device)
assert second_owner_token, error

device = 'd' * 43
token, error = app.login(email, password, device)
assert token, error

# Recreating the service must preserve both approval and the device binding.
restarted = Access(None, *settings, database_url=database)
assert restarted.session(token, device)[0] == email
assert restarted.session(legacy_token, legacy_device)[0] == owner
assert restarted.session(owner_token, owner_device)[0] == owner
assert restarted.session(second_owner_token, second_owner_device)[0] == owner
assert not restarted.session(second_owner_token, owner_device)[0]
pending = 'pending@gmail.com'
challenge, error = app.register(pending, password, notice_version=REGISTRATION_NOTICE_VERSION)
assert challenge, error
assert restarted.verify(challenge, mail[pending])
assert 'onayı bekleniyor' in restarted.login(pending, password, device)[1]
assert restarted.recent_accounts(device) == [email]
assert restarted.recent_accounts('unseen-device') == []
with build_server(restarted, port=0) as service:
    thread = threading.Thread(target=service.serve_forever, daemon=True)
    thread.start()
    try:
        for headers, expected_status, expected_account in (
            ({}, 401, None), ({'Cookie': '__Host-px-session=' + token}, 401, None),
            ({'Cookie': f'__Host-px-session={token}; __Host-px-device={device}'}, 204, email),
        ):
            client = http.client.HTTPConnection('127.0.0.1', service.server_port, timeout=8)
            try:
                client.request('GET', '/session/android', headers=headers)
                response = client.getresponse()
                assert response.status == expected_status
                assert response.getheader('X-ProfilX-Account') == expected_account
            finally:
                client.close()
        client = http.client.HTTPConnection('127.0.0.1', service.server_port, timeout=8)
        try:
            headers = {'Origin': settings[0], 'Content-Type': 'application/json', 'If-Match': '"0"',
                       'Cookie': f'__Host-px-session={token}; __Host-px-device={device}'}
            project = json.dumps({'format': 1, 'positions': {}, 'files': [], 'productionTrace': {}})
            client.request('POST', '/api/workshop-project', project, headers)
            response = client.getresponse()
            assert response.status == 204 and response.getheader('ETag') == '"1"'
            response.read()
            client.request('GET', '/api/workshop-project', headers=headers)
            response = client.getresponse()
            assert response.status == 200 and response.getheader('ETag') == '"1"'
            assert json.loads(response.read()) == json.loads(project)
        finally:
            client.close()
        client = http.client.HTTPConnection('127.0.0.1', service.server_port, timeout=8)
        try:
            headers = {'Origin': settings[0], 'Content-Type': 'application/json',
                       'Cookie': f'__Host-px-session={token}; __Host-px-device={device}'}
            owner_headers = {**headers, 'Cookie': f'__Host-px-session={owner_token}; __Host-px-device={owner_device}'}
            client.request('POST', '/api/chat', json.dumps({
                'action': 'profile', 'company': 'ProfilX', 'first_name': 'Yönetici', 'last_name': 'Test',
            }), owner_headers)
            response = client.getresponse()
            assert response.status == 200 and json.loads(response.read()) == {'ok': True}
            client.request('GET', '/api/chat?view=profile', headers=owner_headers)
            response = client.getresponse()
            assert response.status == 200
            owner_id = json.loads(response.read())['profile']['id']
            client.request('POST', '/api/chat', json.dumps({
                'action': 'group_create', 'name': 'Firmalar Arası Sohbet', 'members': [owner_id],
            }), headers)
            response = client.getresponse()
            assert response.status == 200
            group = json.loads(response.read())['group']['id']
            expected = ('Cam ölçüsü 1400 mm', 'Cam ölçüsü 1450 mm')
            for message in expected:
                client.request('POST', '/api/chat', json.dumps({
                    'action': 'send', 'peer': group, 'message': message,
                }), headers)
                response = client.getresponse()
                assert response.status == 200 and json.loads(response.read()) == {'ok': True}
            client.request('GET', '/api/chat?view=messages&peer=' + group, headers=owner_headers)
            response = client.getresponse()
            assert response.status == 200
            messages = json.loads(response.read())['messages']
            assert sorted(item['body'] for item in messages) == sorted(expected)
            assert set(messages[0]['author']) == {'id', 'company', 'first_name', 'has_avatar'}
            client.request('GET', '/api/chat?view=notices', headers=owner_headers)
            response = client.getresponse()
            assert response.status == 200
            assert [entry['peer'] for entry in json.loads(response.read())['entries']] == [group, group]
        finally:
            client.close()
        for account_token, account_device, expected_status in (
            (token, device, 403), (owner_token, owner_device, 200),
            (second_owner_token, second_owner_device, 200),
        ):
            client = http.client.HTTPConnection('127.0.0.1', service.server_port, timeout=8)
            try:
                client.request('GET', '/admin?app=android', headers={
                    'Cookie': f'__Host-px-session={account_token}; __Host-px-device={account_device}',
                })
                response = client.getresponse()
                assert response.status == expected_status
                if expected_status == 200:
                    page = response.read().decode()
                    assert 'Erişim yönetimi' in page
                    assert pending in page and 'Yetki bekleniyor' in page
            finally:
                client.close()
        client = http.client.HTTPConnection('127.0.0.1', service.server_port, timeout=8)
        try:
            cookie = f'__Host-px-session={token}; __Host-px-device={device}'
            provider = {'X-ProfilX-Cut-Vision-Provider': 'gemini'}
            with patch.dict(os.environ, {'PROFILX_GEMINI_API_KEY': ''}):
                client.request('GET', '/api/cut-vision', headers={'Cookie': cookie, **provider})
                disabled = client.getresponse()
                assert disabled.status == 503
                disabled.read()
                photo = b'\xff\xd8\xfftest\xff\xd9'
                with patch('handwritten_lengths.scan_lengths', return_value=[2245, None, 6523]) as local:
                    client.request('POST', '/api/cut-vision', photo, {
                        'Cookie': cookie, 'Origin': settings[0], 'Content-Type': 'image/jpeg',
                        **provider, 'X-ProfilX-Vision-Mode': 'drawing-cuts'})
                    scanned = client.getresponse()
                    assert scanned.status == 200
                    assert [row['length_tenths_mm'] for row in json.loads(scanned.read())['rows']] == [2245, None, 6523]
                    local.assert_called_once_with(photo)
            with patch.dict(os.environ, {'PROFILX_GEMINI_API_KEY': 'ci-only'}):
                client.request('GET', '/api/cut-vision')
                unauthorized = client.getresponse()
                assert unauthorized.status == 401
                unauthorized.read()
                client.request('GET', '/api/cut-vision', headers={'Cookie': cookie, **provider})
                available = client.getresponse()
                assert available.status == 204
                available.read()
                photo = b'\xff\xd8\xfftest\xff\xd9'
                vision_headers = {'Cookie': cookie, 'Origin': settings[0], 'Content-Type': 'image/jpeg'}
                with patch('server.scan_cut_photo', return_value={'rows': [], 'summary': 'Okunamadı'}) as scan:
                    client.request('POST', '/api/cut-vision', photo, vision_headers)
                    old_client = client.getresponse()
                    assert old_client.status == 409
                    old_client.read()
                    scan.assert_not_called()
                    client.request('POST', '/api/cut-vision', photo, {**vision_headers, **provider})
                    scanned = client.getresponse()
                    assert scanned.status == 200 and json.loads(scanned.read())['rows'] == []
                    scan.assert_called_once_with(photo, 'ci-only')
                with patch('server.scan_drawing_photo', return_value={
                        'width_tenths_mm': 24000, 'height_tenths_mm': None, 'summary': 'Boy okunamadı.'}) as drawing:
                    client.request('POST', '/api/cut-vision', photo, {
                        **vision_headers, **provider, 'X-ProfilX-Vision-Mode': 'drawing'})
                    scanned = client.getresponse()
                    assert scanned.status == 200
                    assert json.loads(scanned.read())['width_tenths_mm'] == 24000
                    drawing.assert_called_once_with(photo, 'ci-only')
                raw_drawing = {'rows': [], 'drawing_detected': True, 'width_tenths_mm': 22000,
                               'height_tenths_mm': None, 'summary': 'En: 220 cm. Boy belirsiz.'}
                with patch('server.gemini_photo', return_value=raw_drawing) as scan:
                    client.request('POST', '/api/cut-vision', photo, {
                        **vision_headers, **provider, 'X-ProfilX-Vision-Mode': 'auto'})
                    scanned = client.getresponse()
                    assert scanned.status == 200
                    report = json.loads(scanned.read())
                    assert report['rows'] == []
                    assert report['drawing'] == {'width_tenths_mm': 22000, 'height_tenths_mm': None,
                                                  'summary': 'En: 220 cm. Boy belirsiz.'}
                    assert scan.call_count == 1
                    assert scan.call_args.args[3]['properties']['drawing_detected']['type'] == 'boolean'
                with patch('server.scan_cut_photo', side_effect=HTTPError(
                        'https://generativelanguage.googleapis.com', 429, 'Quota', {}, None)):
                    client.request('POST', '/api/cut-vision', photo, {**vision_headers, **provider})
                    quota = client.getresponse()
                    assert quota.status == 429
                    quota.read()
            headers = {'Cookie': cookie, 'Origin': settings[0],
                       'Content-Type': 'application/x-www-form-urlencoded'}
            client.request('POST', '/logout', 'app=android&logout=1', headers)
            response = client.getresponse()
            assert response.status == 303 and response.getheader('Location') == '/login?app=android'
            response.read()
            assert not restarted.session(token, device)[0]

            headers['Cookie'] = f'__Host-px-device={device}'
            client.request('POST', '/login', 'app=android&pick=client%40gmail.com', headers)
            response = client.getresponse()
            page = response.read().decode()
            assert response.status == 200 and 'Daha önce giriş yapılan hesaplar' in page
            assert f'name="email" value="{email}"' in page

            client.request('POST', '/login', 'app=android&pick=owner%40gmail.com', headers)
            response = client.getresponse()
            assert 'name="email" value=""' in response.read().decode()
        finally:
            client.close()
    finally:
        service.shutdown()
        thread.join()

assert not restarted.login(email, password, 'device-two')[0]
new_token, error = restarted.login(email, password, device)
assert new_token, error
switched, error = restarted.login(owner, password, device, previous_session=new_token, previous_account=email)
assert switched, error
assert not restarted.session(new_token, device)[0]
assert restarted.recent_accounts(device) == [owner, email]
restarted.logout(owner_token)
assert not restarted.session(owner_token, owner_device)[0]
assert restarted.session(second_owner_token, second_owner_device)[0] == owner
restarted.change_access(owner, 'reset')
assert not restarted.session(second_owner_token, second_owner_device)[0]
assert not restarted.session(legacy_token, legacy_device)[0]
restarted.change_access(email, 'reset')
assert not restarted.session(token, device)[0]
assert restarted.login(email, password, 'device-two')[0]
assert restarted.rate('ci-rate', 1, 30)
assert not restarted.rate('ci-rate', 1, 30)

now = timestamp()
restarted.change_access(email, 'approve', (now - 60, now + 3600, 2))
first_token, error = restarted.login(email, password, 'device-two')
assert first_token, error
second_token, error = restarted.login(email, password, 'device-three')
assert second_token, error
assert restarted.session(first_token, 'device-two')[0] == email
assert restarted.session(second_token, 'device-three')[0] == email
assert 'Cihaz sınırına' in restarted.login(email, password, 'device-four')[1]
restarted.change_access(email, 'approve', (now - 60, now + 3600, 1))
assert restarted.session(first_token, 'device-two')[0] == email
assert not restarted.session(second_token, 'device-three')[0]
with patch('server.timestamp', return_value=now + 3600):
    assert not restarted.session(first_token, 'device-two')[0]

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

vision_response = MagicMock()
result_json = json.dumps({
    'summary': 'Kontrol edin.',
    'rows': [{'code': 'B15117', 'name': 'Yan dikme', 'length_tenths_mm': None,
              'quantity': 2, 'note': 'El yazısı ölçüsü belirsiz.',
              'section_box': [100, 30, 160, 140]},
             {'code': 'B15118', 'name': 'Yan dikme', 'length_tenths_mm': 15000,
              'quantity': 2, 'note': '', 'section_box': [0, 0, 1000, 1000]}],
})
with patch('server.json.load', return_value={
    'candidates': [{'finishReason': 'STOP', 'content': {'parts': [
        {'thought': True, 'text': 'Ignored reasoning'}, {'text': result_json},
    ]}}],
}), patch('server.urlopen', return_value=vision_response) as request:
    result = scan_cut_photo(b'demo', 'ci-only')
    assert result['rows'][0]['length_tenths_mm'] is None
    assert result['rows'][0]['quantity'] == 2
    assert result['rows'][0]['section_box'] == [100, 30, 160, 140]
    assert result['rows'][1]['section_box'] is None
    sent = request.call_args.args[0]
    payload = json.loads(sent.data)
    assert sent.full_url == 'https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:generateContent'
    assert sent.get_header('X-goog-api-key') == 'ci-only'
    config = payload['generationConfig']
    assert config['responseMimeType'] == 'application/json'
    assert config['responseJsonSchema']['properties']['rows']['type'] == 'array'
    assert payload['contents'][0]['parts'][0]['inlineData']['mimeType'] == 'image/jpeg'
    assert payload['contents'][0]['parts'][0]['inlineData']['data'] == 'ZGVtbw=='

print('Mocked Gemini request and unreadable values passed.')
assert validate_drawing_output({
    'width_tenths_mm': 24000, 'height_tenths_mm': True, 'summary': 'Boy okunamadı.',
}) == {'width_tenths_mm': 24000, 'height_tenths_mm': None, 'summary': 'Boy okunamadı.'}

with patch('server.gemini_photo', return_value={
    'rows': [], 'drawing_detected': False, 'width_tenths_mm': 22000,
    'height_tenths_mm': 25000, 'summary': 'Çizim bulunamadı.',
}):
    assert 'drawing' not in scan_auto_photo(b'demo', 'ci-only')

with patch('server.gemini_photo', return_value={
    'rows': [{'code': 'B15115', 'name': 'Yatay kayıt', 'length_tenths_mm': 19000,
              'quantity': None, 'section_box': None}],
    'drawing_detected': True, 'width_tenths_mm': 22000,
    'height_tenths_mm': 24000, 'summary': 'Krokideki yatay kayıt.',
}) as gemini:
    optimization = scan_drawing_cuts(b'demo', 'ci-only')
    assert optimization['drawing']['width_tenths_mm'] == 22000
    assert optimization['rows'][0]['length_tenths_mm'] == 19000
    assert optimization['rows'][0]['quantity'] is None
    assert 'Do not convert the overall width or height to cut pieces' in gemini.call_args.args[2]

loose_result = {
    'rows': [{'code': '', 'name': '', 'length_tenths_mm': 2245, 'quantity': None},
             {'code': '', 'name': '', 'length_tenths_mm': 2844, 'quantity': None}],
    'drawing_detected': False, 'standalone_list': True,
    'width_tenths_mm': None, 'height_tenths_mm': None, 'summary': 'Adsız ölçü listesi.',
}
with patch('server.gemini_photo', return_value=loose_result):
    assert [row['length_tenths_mm'] for row in scan_drawing_cuts(b'demo', 'ci-only')['rows']] == [2245, 2844]
    assert scan_auto_photo(b'demo', 'ci-only')['rows'][0]['quantity'] is None
with patch('server.gemini_photo', return_value={**loose_result, 'standalone_list': False}):
    assert scan_auto_photo(b'demo', 'ci-only')['rows'] == []

layout = {
    'frame_count': 1,
    'records': [[380, 0, 380, 1000], [380, 620, 1000, 620], [1000, 620, 380, 620],
                [0, 0, 500, 400]],
    'panels': [{'x': 200, 'y': 500, 'kind': 'left'}, {'x': 700, 'y': 300, 'kind': 'fixed'}],
}
geometry = validate_drawing_output({
    'summary': 'Kasa ve iki kayıt', 'width_tenths_mm': 30000, 'height_tenths_mm': None, 'layout': layout,
})['layout']
assert geometry['records'] == [(380, 0, 380, 1000), (380, 620, 1000, 620)]
assert geometry['panels'] == layout['panels']
assert validate_drawing_output({
    'summary': 'İki kasa', 'layout': {**layout, 'frame_count': 2},
})['layout'] == {'frame_count': 2, 'records': [], 'panels': []}

# Unitless handwritten dimensions remain separate until the operator selects cm or mm.
handwritten = validate_drawing_output({
    'summary':'P7 kroki', 'width_tenths_mm':None, 'height_tenths_mm':None,
    'raw_width':'89,5', 'raw_height':'244', 'position':'P7', 'quantity':None,
    'layout':{'frame_count':1,'records':[[0,180,1000,180]],
              'panels':[{'x':500,'y':90,'kind':'unknown'}, {'x':500,'y':600,'kind':'opening_unknown'}]},
})
assert handwritten['raw_width']=='89,5' and handwritten['raw_height']=='244'
assert handwritten['width_tenths_mm'] is None and handwritten['position']=='P7'
assert handwritten['layout']['panels'][1]['kind']=='opening_unknown'
assert 'raw_width' not in validate_drawing_output({'summary':'x','raw_width':'P7'})
