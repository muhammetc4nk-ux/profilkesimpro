'use strict';

(() => {
  const get = id => document.getElementById('chat-' + id);
  const profileForm = get('profile-form');
  const sendForm = get('send');
  const searchForm = get('search');
  const photoForm = get('photo-form');
  const messages = get('messages');
  const clock = new Intl.DateTimeFormat('tr-TR', {dateStyle: 'short', timeStyle: 'short'});
  let profile = null;
  let view = 'profile';
  let peer = null;
  let generation = 0;
  let older = false;
  let loadingOlder = false;
  let history = new Map();
  const drafts = new Map();
  let sentUntil = 0;
  let sending = false;
  let photoVersion = 0;
  let peopleSnapshot = '';
  let initialError = false;

  function status(message = '') {
    get('status').textContent = message;
  }

  async function api(query, data) {
    const response = await fetch('/api/chat' + (query ? '?' + new URLSearchParams(query) : ''), {
      cache: 'no-store',
      ...(data ? {method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify(data)} : {})
    });
    const result = await response.json();
    if (!response.ok) {
      const error = new Error(result.error || 'Sohbet isteği tamamlanamadı.');
      error.wait = result.retry_after;
      throw error;
    }
    return result;
  }

  function person(user) {
    const row = document.createElement('div');
    row.className = 'chat-person';
    const avatar = document.createElement(user.has_avatar ? 'img' : 'span');
    avatar.className = 'chat-avatar';
    if (user.has_avatar) {
      avatar.alt = '';
      avatar.loading = 'lazy';
      avatar.src = '/chat/avatar/' + encodeURIComponent(user.id) + (user.id === profile?.id && photoVersion ? '?v=' + photoVersion : '');
    } else {
      avatar.textContent = [...user.first_name][0]?.toLocaleUpperCase('tr-TR') || '';
      avatar.setAttribute('aria-hidden', 'true');
    }
    const name = document.createElement('strong');
    name.className = 'chat-name';
    name.textContent = user.company + ' · ' + user.first_name;
    row.append(avatar, name);
    return row;
  }

  function button(label, action, secondary = false) {
    const control = document.createElement('button');
    control.type = 'button';
    control.textContent = label;
    if (secondary) control.className = 'access-secondary';
    control.addEventListener('click', async () => {
      control.disabled = true;
      try { await action(); } catch (error) { status(error.message); }
      finally { control.disabled = false; }
    });
    return control;
  }

  function setView(next, contact = null) {
    const changed = next !== view || contact?.id !== peer?.id;
    if (changed && ['general', 'private'].includes(view)) {
      drafts.set(peer?.id ?? '', sendForm.elements.message.value);
    }
    view = next;
    peer = contact;
    if (changed) {
      sendForm.elements.message.value = drafts.get(peer?.id ?? '') || '';
      generation++;
      history = new Map();
      messages.replaceChildren();
      older = false;
      loadingOlder = false;
      get('older').hidden = true;
      peopleSnapshot = '';
    }
    get('workspace').hidden = !profile;
    get('profile').hidden = view !== 'profile';
    get('people').hidden = view !== 'people';
    get('thread').hidden = !['general', 'private'].includes(view);
    get('thread-title').textContent = contact ? contact.company + ' · ' + contact.first_name : 'Genel sohbet';
    document.querySelectorAll('.chat-tabs button').forEach(control => {
      control.setAttribute('aria-pressed', String(control.dataset.view === (view === 'private' ? 'people' : view)));
    });
    if (view === 'people') refreshPeople().catch(error => status(error.message));
    if (['general', 'private'].includes(view)) refreshThread().catch(error => status(error.message));
  }

  async function updateProfile() {
    ({profile} = await api({view: 'profile'}));
    get('photo').hidden = !profile;
    get('photo-remove').hidden = !profile?.has_avatar;
    get('own-card').replaceChildren();
    if (profile) {
      get('own-card').append(person(profile));
      for (const field of ['company', 'first_name', 'last_name']) profileForm.elements[field].value = profile[field];
    }
  }

  function limit(seconds) {
    if (Number.isFinite(seconds) && seconds > 0) {
      sentUntil = Math.max(sentUntil, Date.now() + seconds * 1000);
    }
    drawCountdown();
  }

  function drawCountdown() {
    const wait = Math.max(0, Math.ceil((sentUntil - Date.now()) / 1000));
    get('countdown').textContent = wait ? 'Yeni mesaj için ' + wait + ' sn' : '';
    sendForm.querySelector('button').disabled = !profile || sending || !!wait;
  }

  function renderMessages() {
    const bottom = messages.scrollHeight - messages.scrollTop - messages.clientHeight < 30;
    const oldTop = messages.scrollTop;
    const items = [];
    if (!history.size) {
      const empty = document.createElement('li');
      empty.textContent = 'Henüz mesaj yok.';
      items.push(empty);
    }
    for (const message of history.values()) {
      const item = document.createElement('li');
      const time = document.createElement('time');
      time.className = 'chat-meta';
      time.dateTime = new Date(message.created).toISOString();
      time.textContent = clock.format(new Date(message.created));
      const header = person(message.author);
      header.append(time);
      const body = document.createElement('p');
      body.className = 'chat-body';
      body.textContent = message.body;
      item.append(header, body);
      items.push(item);
    }
    messages.replaceChildren(...items);
    messages.scrollTop = bottom ? messages.scrollHeight : oldTop;
    get('older').hidden = !older;
  }

  let threadRead = 0;
  async function refreshThread(before = '') {
    const epoch = generation;
    const requestId = ++threadRead;
    const result = await api({view: 'messages', ...(peer ? {peer: peer.id} : {}), ...(before ? {before} : {})});
    if (epoch !== generation || requestId !== threadRead) return;
    limit(result.retry_after);
    const previous = [...history.keys()].join();
    const oldHeight = messages.scrollHeight;
    const oldTop = messages.scrollTop;
    const oldOlder = older;
    if (before || !history.size) older = result.older;
    const combined = [...(before ? result.messages : history.values()), ...(before ? history.values() : result.messages)];
    combined.sort((a, b) => a.created - b.created || a.id.localeCompare(b.id));
    history = new Map(combined.map(item => [item.id, item]));
    if (previous !== [...history.keys()].join() || !messages.childElementCount || oldOlder !== older) renderMessages();
    if (before) messages.scrollTop = oldTop + messages.scrollHeight - oldHeight;
  }

  const relationLabels = {
    none: [['Arkadaş ekle', 'request']],
    sent: [['İsteği geri al', 'remove']],
    received: [['Kabul et', 'accept'], ['Reddet', 'decline']],
    friend: [['Özel sohbet aç', 'chat'], ['Arkadaşlıktan çıkar', 'remove']]
  };

  function renderPeople(target, users, emptyLabel) {
    target.replaceChildren();
    if (!users.length) {
      const empty = document.createElement('li');
      empty.textContent = emptyLabel;
      target.append(empty);
    }
    for (const user of users) {
      const item = document.createElement('li');
      item.append(person(user));
      for (const [title, action] of relationLabels[user.status]) {
        item.append(button(title, async () => {
          status();
          if (action === 'chat') {
            setView('private', user);
          } else {
            await api(null, {action, peer: user.id});
            await refreshPeople();
            status(action === 'request' ? 'Arkadaşlık isteği gönderildi.' : 'Arkadaş listesi güncellendi.');
          }
        }, ['decline', 'remove'].includes(action)));
      }
      target.append(item);
    }
  }

  let peopleRead = 0;
  async function refreshPeople() {
    const epoch = generation;
    const requestId = ++peopleRead;
    const result = await api({view: 'people', q: searchForm.elements.q.value.trim()});
    if (epoch !== generation || requestId !== peopleRead) return;
    const snapshot = JSON.stringify(result);
    if (snapshot === peopleSnapshot) return;
    peopleSnapshot = snapshot;
    renderPeople(get('friends'), result.friends, 'Henüz arkadaşın veya arkadaşlık isteğin yok.');
    renderPeople(get('directory'), result.directory, 'Aramana uyan firma bulunamadı.');
  }

  async function savePhoto(image) {
    await api(null, {action: 'avatar', image});
    photoVersion = Date.now();
    photoForm.reset();
    await updateProfile();
    status(image ? 'Profil fotoğrafı kaydedildi.' : 'Profil fotoğrafı kaldırıldı.');
  }

  async function scaledImage(file) {
    if (!file || !['image/jpeg', 'image/png', 'image/webp'].includes(file.type) || file.size > 20 * 1024 * 1024) {
      throw new Error('20 MB veya daha küçük bir JPEG, PNG ya da WebP fotoğraf seç.');
    }
    const url = URL.createObjectURL(file);
    try {
      const image = new Image();
      image.src = url;
      await image.decode();
      const canvas = document.createElement('canvas');
      const scale = Math.min(1, 480 / Math.max(image.naturalWidth, image.naturalHeight));
      canvas.width = Math.max(1, Math.round(image.naturalWidth * scale));
      canvas.height = Math.max(1, Math.round(image.naturalHeight * scale));
      const paint = canvas.getContext('2d');
      paint.fillStyle = '#182e3a';
      paint.fillRect(0, 0, canvas.width, canvas.height);
      paint.drawImage(image, 0, 0, canvas.width, canvas.height);
      return canvas.toDataURL('image/jpeg', 0.88);
    } finally {
      URL.revokeObjectURL(url);
    }
  }

  function submit(form, operation) {
    form.addEventListener('submit', async event => {
      event.preventDefault();
      const submitter = form.querySelector('button');
      if (submitter.disabled) return;
      submitter.disabled = true;
      status();
      try { await operation(); } catch (error) { status(error.message); }
      finally { submitter.disabled = false; }
    });
  }

  submit(profileForm, async () => {
    const newProfile = !profile;
    await api(null, {action: 'profile', ...Object.fromEntries(new FormData(profileForm))});
    await updateProfile();
    if (newProfile) setView('general');
    status('Sohbet profili kaydedildi.');
  });
  submit(photoForm, async () => savePhoto(await scaledImage(photoForm.elements.photo.files[0])));
  get('photo-remove').addEventListener('click', () => savePhoto('').catch(error => status(error.message)));
  submit(searchForm, refreshPeople);
  sendForm.addEventListener('submit', async event => {
    event.preventDefault();
    if (sending || Date.now() < sentUntil) return;
    const field = sendForm.elements.message;
    const draft = field.value;
    const room = peer?.id ?? null;
    const epoch = generation;
    sending = true;
    drawCountdown();
    status();
    try {
      const result = await api(null, {action: 'send', message: draft, peer: room});
      if (epoch === generation && field.value === draft) field.value = '';
      if (drafts.get(room ?? '') === draft) drafts.delete(room ?? '');
      limit(result.retry_after);
      if (epoch === generation) await refreshThread();
    } catch (error) {
      limit(error.wait);
      if (epoch === generation) status(error.message);
    } finally {
      sending = false;
      drawCountdown();
    }
  });
  get('older').addEventListener('click', async () => {
    const first = history.keys().next().value;
    if (!first || loadingOlder) return;
    loadingOlder = true;
    try { await refreshThread(first); } catch (error) { status(error.message); }
    finally { loadingOlder = false; }
  });
  document.querySelectorAll('.chat-tabs button').forEach(control => control.addEventListener('click', () => {
    status();
    setView(control.dataset.view);
  }));

  updateProfile().then(() => setView(profile ? 'general' : 'profile')).catch(error => {
    initialError = true;
    status(error.message);
  });
  setInterval(drawCountdown, 250);
  setInterval(() => {
    if (document.hidden || initialError || !profile) return;
    if (view === 'people') refreshPeople().catch(error => status(error.message));
    if (!loadingOlder && ['general', 'private'].includes(view)) refreshThread().catch(error => status(error.message));
  }, 3500);
})();
