'use strict';

(() => {
  const get = id => document.getElementById('chat-' + id);
  const profileForm = get('profile-form');
  const sendForm = get('send');
  const searchForm = get('search');
  const photoForm = get('photo-form');
  const messages = get('messages');
  const latest = get('latest');
  const shell = document.querySelector('.chat-shell');
  const wideChat = matchMedia('(min-width: 980px)');
  const clock = new Intl.DateTimeFormat('tr-TR', {dateStyle: 'short', timeStyle: 'short'});
  const shortClock = new Intl.DateTimeFormat('tr-TR', {timeStyle: 'short'});
  const shortDate = new Intl.DateTimeFormat('tr-TR', {dateStyle: 'short'});
  const activityClock = new Intl.DateTimeFormat('tr-TR', {
    dateStyle: 'medium', timeStyle: 'short', timeZone: 'Europe/Istanbul',
  });

  function showActivity(target, activity) {
    const label = activity?.online ? 'Çevrimiçi' :
      Number.isFinite(activity?.last_seen) ? 'Son görülme · ' + activityClock.format(activity.last_seen) : '';
    if (target.textContent !== label) target.textContent = label;
    target.hidden = !label;
    target.classList.toggle('chat-activity-online', Boolean(activity?.online));
  }

  function appendActivity(parent, activity) {
    if (!activity) return;
    const line = document.createElement('small');
    line.className = 'chat-activity';
    showActivity(line, activity);
    parent.append(line);
  }
  const backupClock = new Intl.DateTimeFormat('tr-TR', {
    dateStyle: 'short', timeStyle: 'short', timeZone: 'Europe/Istanbul',
  });
  let profile = null;
  let view = 'profile';
  let peer = null;
  let generation = 0;
  let older = false;
  let loadingOlder = false;
  let history = new Map();
  let recordedReads = new Set();
  let sendingReads = false;
  let clearedAt = 0;
  const drafts = new Map();
  const personDialog = get('person-dialog');
  const messageSearch = get('message-search');
  const mentionQuery = get('mention-query');
  let replyTo = null;
  let selectedMentions = new Map();
  let messageQuery = '';
  let profileRequest = 0;
  let mentionRequest = 0;
  let sending = false;
  let selected = null;
  let recording = null;
  let microphonePending = false;
  const maxBytes = 5 * 1024 * 1024;
  const mobile = new URLSearchParams(location.search).get('app') === 'android';
  const recordButton = get('record');
  const recordPreview = get('record-preview');
  const imagePreview = get('image-preview');
  let preparingPhoto = false;
  const linkField = sendForm.elements.link;
  const linkToggle = get('link-toggle');
  let previewUrl = null;
  const sendButton = sendForm.querySelector('button[type="submit"]');
  let photoVersion = 0;
  let peopleSnapshot = '';
  let directory = {search: null, items: [], next: null};
  let morePending = false;
  let initialError = false;

  function status(message = '') {
    const inThread = view === 'private';
    get('status').textContent = inThread ? '' : message;
    get('compose-status').textContent = inThread ? message : '';
  }

  async function api(query, data) {
    const response = await fetch('/api/chat' + (query ? '?' + new URLSearchParams(query) : ''), {
      cache: 'no-store',
      ...(data ? {method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify(data)} : {})
    });
    const result = await response.json();
    if (!response.ok) {
      const error = new Error(result.error || 'Sohbet isteği tamamlanamadı.');
      error.status = response.status;
      throw error;
    }
    return result;
  }

  let activeStatuses = new Map();
  function reflectStatus(avatar) {
    const entry = activeStatuses.get(avatar.dataset.statusAuthor);
    const active = Boolean(entry && entry.expires > Date.now());
    avatar.classList.toggle('chat-avatar-status', active);
    if (avatar.matches('button')) {
      avatar.disabled = !active && avatar.dataset.profileFallback !== 'true';
      const name = avatar.dataset.personName;
      const label = active ? name + ' · Durumu görüntüle' : name + ' · Profili aç';
      if (avatar.disabled) avatar.removeAttribute('aria-label');
      else avatar.setAttribute('aria-label', label);
    }
    if (active) avatar.title = 'Durumu görüntüle';
    else avatar.removeAttribute('title');
  }

  function personAvatar(user, profileFallback, actionable) {
    const avatar = document.createElement(actionable ? 'button' : 'span');
    avatar.className = 'chat-avatar';
    avatar.dataset.statusAuthor = user.id;
    avatar.dataset.personName = user.first_name;
    avatar.dataset.profileFallback = String(profileFallback);
    const initial = [...user.first_name][0]?.toLocaleUpperCase('tr-TR') || '';
    avatar.textContent = initial;
    if (actionable) {
      avatar.type = 'button';
      avatar.addEventListener('click', async () => {
        const entry = activeStatuses.get(user.id);
        try {
          if (entry && entry.expires > Date.now()) await openStatus(entry);
          else if (profileFallback) await previewProfile(user);
          else reflectStatus(avatar);
        } catch (error) {
          if (error.status === 404 || error.status === 403) refreshStatuses().catch(() => {});
          status(error.message);
        }
      });
    } else avatar.setAttribute('aria-hidden', 'true');
    if (user.has_avatar) {
      const image = document.createElement('img');
      image.alt = '';
      image.loading = 'lazy';
      image.addEventListener('error', () => { avatar.textContent = initial; }, {once: true});
      image.src = '/chat/avatar/' + encodeURIComponent(user.id) + (user.id === profile?.id && photoVersion ? '?v=' + photoVersion : '');
      avatar.replaceChildren(image);
    }
    reflectStatus(avatar);
    return avatar;
  }

  function person(user, interactive = true, statusButton = interactive) {
    const row = document.createElement('div');
    row.className = 'chat-person' + (user.admin ? ' chat-admin' : '');
    const avatar = personAvatar(user, interactive, statusButton);
    const name = document.createElement('strong');
    name.className = 'chat-name';
    name.textContent = user.first_name;
    const company = document.createElement('span');
    company.className = 'chat-company';
    company.textContent = user.company;
    const separator = document.createElement('span');
    separator.className = 'chat-identity-separator';
    separator.textContent = ' · ';
    const details = document.createElement(interactive ? 'button' : 'span');
    if (interactive) details.type = 'button';
    details.className = 'chat-person-button';
    details.setAttribute('aria-label', user.company + ' · ' + user.first_name + ' profilini aç');
    if (user.admin || user.company_owner || user.trade_role) {
      const badges = document.createElement('span');
      badges.className = 'chat-badges';
      for (const [enabled, style, label] of [[user.admin, 'chat-admin-tag', '✦ Yönetici ✦'],
          [user.company_owner, 'chat-company-tag', 'Firma Sahibi'],
          [user.trade_role, 'chat-company-tag', user.trade_role]]) {
        if (!enabled) continue;
        const mark = document.createElement('span');
        mark.className = style;
        mark.textContent = label;
        badges.append(mark);
      }
      details.append(badges);
    }
    details.append(company, separator, name);
    if (interactive) {
      details.addEventListener('click', () => previewProfile(user).catch(error => status(error.message)));
    }
    row.append(avatar, details);
    return row;
  }

  async function previewProfile(user) {
    const request = ++profileRequest;
    const privateMessage = get('person-message');
    const block = get('person-block');
    block.hidden = true;
    const roleForm = get('person-role');
    const editor = get('person-edit');
    const editForm = get('person-edit-form');
    const editStatus = get('person-edit-status');
    editor.hidden = true;
    editor.open = false;
    editStatus.textContent = '';
    roleForm.hidden = true;
    get('person-info').textContent = user.first_name;
    get('person-location').textContent = '';
    showActivity(get('person-activity'), null);
    get('person-links').replaceChildren();
    const email = get('person-email');
    email.hidden = true;
    email.textContent = '';
    get('person-hint').textContent = 'Profil yükleniyor…';
    get('person-call').hidden = true;
    get('person-video').hidden = true;
    get('person-tag').hidden = true;
    privateMessage.hidden = false;
    privateMessage.textContent = 'Özel mesaj gönder';
    privateMessage.disabled = true;
    if (!personDialog.open) personDialog.showModal();
    let details, editableProfile, adminEmail;
    try {
      ({profile: details, editable_profile: editableProfile, admin_email: adminEmail} = await api({view: 'public_profile', peer: user.id}));
    } catch (error) {
      if (request === profileRequest) get('person-hint').textContent = error.message;
      return;
    }
    if (request !== profileRequest) return;
    const summary = person(details, false, true);
    const identity = summary.querySelector('.chat-person-button');
    identity.replaceWith(...identity.childNodes);
    get('person-info').replaceChildren(summary);
    get('person-location').textContent = [details.city, details.district].filter(Boolean).join(' / ');
    showActivity(get('person-activity'), details.activity);
    const links = get('person-links');
    for (const [label, url] of [['Dükkân konumunu aç', details.map_url], ['Web sitesini aç', details.website]]) {
      if (!url?.startsWith('https://')) continue;
      const link = document.createElement('a');
      link.className = 'button access-secondary';
      if (!mobile) link.target = '_blank';
      link.rel = 'noopener noreferrer';
      link.href = url;
      link.textContent = label;
      links.append(link);
    }
    if (adminEmail) {
      email.textContent = 'E-posta: ' + adminEmail;
      email.hidden = false;
    }
    const call = get('person-call');
    const tag = get('person-tag');
    const self = details.id === profile?.id;
    if (editableProfile) {
      for (const field of ['company', 'first_name', 'last_name']) {
        editForm.elements[field].value = editableProfile[field];
      }
      editor.hidden = false;
      editForm.onsubmit = async event => {
        event.preventDefault();
        const save = editForm.querySelector('button');
        if (save.disabled) return;
        save.disabled = true;
        editStatus.textContent = '';
        try {
          await api(null, {action: 'admin_edit_profile', peer: details.id,
            ...Object.fromEntries(new FormData(editForm))});
          if (self) await updateProfile();
          if (view === 'people') {
            directory = {search: null, items: [], next: null};
            await refreshPeople();
          }
          if (view === 'private-list') await refreshPrivateContacts();
          if (view === 'private') await refreshThread();
          if (request === profileRequest) {
            await previewProfile(details);
            if (personDialog.open && profileRequest === request + 1) {
              editor.open = true;
              editStatus.textContent = 'Profil bilgileri kaydedildi.';
            }
          }
        } catch (error) {
          if (request === profileRequest) editStatus.textContent = error.message;
          else status(error.message);
        } finally {
          save.disabled = false;
        }
      };
    }
    const ready = self || (details.can_message && details.chat_available);
    block.hidden = self;
    block.textContent = details.blocked ? 'Engeli kaldır' : 'Engelle';
    block.onclick = async () => {
      block.disabled = true;
      try {
        await api(null, {action: details.blocked ? 'unblock' : 'block', peer: details.id});
        personDialog.close();
        if (view === 'private' && peer?.id === details.id) setView('private-list');
        else if (view === 'private') await refreshThread();
        else if (view === 'settings') await refreshSettings();
        else if (view === 'private-list') await refreshPrivateContacts();
        status(details.blocked ? 'Engel kaldırıldı.' : 'Kişi engellendi.');
      } catch (error) { get('person-hint').textContent = error.message; }
      finally { block.disabled = false; }
    };
    privateMessage.hidden = false;
    privateMessage.textContent = self ? 'Kendime mesaj yaz' : 'Özel mesaj gönder';
    privateMessage.hidden = details.unavailable;
    privateMessage.disabled = !ready && (details.status === 'sent' || !details.chat_available);
    get('person-hint').textContent = details.unavailable ? 'Bu kişiyle iletişim kapalı.' : ready ? '' : details.status === 'sent'
      ? 'Arkadaşlık isteğin onay bekliyor.' : !details.chat_available
      ? 'Bu üye sohbet profilini veya erişimini henüz tamamlamadı.'
      : 'Özel mesaj için önce arkadaşlık isteği onaylanır.';
    privateMessage.onclick = async () => {
      try {
        if (!ready) {
          if (!details.chat_available) throw new Error('Bu üye sohbet profilini veya erişimini henüz tamamlamadı.');
          await api(null, {action: details.status === 'received' ? 'accept' : 'request', peer: details.id});
          if (details.status !== 'received') {
            personDialog.close();
            status('Arkadaşlık isteği gönderildi. Onaylanınca özel mesaj yazabilirsin.');
            return;
          }
        }
        personDialog.close();
        setView('private', details);
        sendForm.elements.message.focus();
      } catch (error) { personDialog.close(); status(error.message); }
    };
    const video = get('person-video');
    video.hidden = !ready || self;
    video.onclick = () => {
      personDialog.close();
      if (recording || microphonePending) return status('Arama için önce ses kaydını durdur.');
      voice.start(details, true).catch(error => status(error.message));
    };
    call.hidden = !ready;
    call.textContent = self ? 'Kendimi ara' : 'Sesli ara';
    call.onclick = () => {
      personDialog.close();
      if (recording || microphonePending) return status('Arama için önce ses kaydını durdur.');
      (self ? voice.test() : voice.start(details)).catch(error => status(error.message));
    };
    tag.hidden = !profile?.admin || !details.chat_available;
    tag.textContent = details.company_owner ? 'Firma Sahibi rozetini kaldır' : 'Firma Sahibi rozeti ver';
    tag.onclick = async () => {
      tag.disabled = true;
      try {
        await api(null, {action: 'company_owner', peer: details.id, enabled: !details.company_owner});
        if (self) await updateProfile();
        if (view === 'people') await refreshPeople();
        if (view === 'private') await refreshThread();
        await previewProfile(details);
      } catch (error) { personDialog.close(); status(error.message); }
      finally { tag.disabled = false; }
    };
    roleForm.hidden = !profile?.admin || (!details.chat_available && !details.trade_role);
    roleForm.elements.role.value = details.trade_role || '';
    roleForm.onsubmit = async event => {
      event.preventDefault();
      const control = roleForm.querySelector('button');
      if (control.disabled) return;
      control.disabled = true;
      const role = roleForm.elements.role.value;
      try {
        await api(null, {action: 'trade_role', peer: details.id, role});
        if (self) await updateProfile();
        if (view === 'people') {
          directory.items = directory.items.map(user => user.id === details.id ? {...user, trade_role: role} : user);
          await refreshPeople();
        }
        if (view === 'private-list') await refreshPrivateContacts();
        if (view === 'private') {
          for (const message of history.values()) {
            if (message.author.id === details.id) message.author = {...message.author, trade_role: role};
          }
          renderMessages();
        }
        if (request === profileRequest) await previewProfile(details);
      } catch (error) {
        if (request === profileRequest) get('person-hint').textContent = error.message;
        else status(error.message);
      } finally {
        control.disabled = false;
      }
    };
  }

  personDialog.addEventListener('close', () => { profileRequest++; });

  function pickReply(message, focus = true) {
    replyTo = message;
    get('reply-draft').hidden = !message;
    get('reply-text').textContent = message ? message.author.first_name + ' · ' + (message.body || 'Ek veya bağlantı').slice(0, 90) : '';
    if (message && focus) sendForm.elements.message.focus();
  }

  async function showMentions(open) {
    get('mentions').hidden = !open;
    get('mention-toggle').setAttribute('aria-expanded', String(open));
    if (!open) {
      mentionRequest++;
      return;
    }
    const epoch = generation;
    const request = ++mentionRequest;
    const search = mentionQuery.value.trim();
    const items = peer?.group
      ? (await api({view: 'group', peer: peer.id})).group.members.filter(user => user.id !== profile.id &&
        (user.company + ' ' + user.first_name).toLocaleLowerCase('tr-TR').includes(search.toLocaleLowerCase('tr-TR')))
      : [peer].filter(user => user && user.id !== profile.id);
    if (epoch !== generation || request !== mentionRequest) return;
    const options = items.slice(0, 8).map(user => button(user.company + ' · ' + user.first_name, () => {
      if (!selectedMentions.has(user.id) && selectedMentions.size >= 5) {
        throw new Error('Bir mesajda en fazla beş kişiden bahsedebilirsin.');
      }
      const field = sendForm.elements.message;
      let start = field.selectionStart ?? field.value.length;
      const end = field.selectionEnd ?? start;
      if (start > 0 && field.value[start - 1] === '@') start--;
      field.setRangeText('@' + user.first_name + ' ', start, end, 'end');
      selectedMentions.set(user.id, user.first_name);
      showMentions(false);
      field.focus();
    }, true));
    if (!options.length) get('mention-options').textContent = 'Kişi bulunamadı.';
    else get('mention-options').replaceChildren(...options);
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

  function updateContactSelection() {
    for (const entry of get('private-list').querySelectorAll('button[data-peer]')) {
      if (view === 'private' && entry.dataset.peer === peer?.id) entry.setAttribute('aria-current', 'true');
      else entry.removeAttribute('aria-current');
    }
  }

  function syncChatPanes() {
    const inThread = view === 'private';
    const inList = view === 'private-list';
    const split = wideChat.matches && (inThread || inList);
    shell.classList.toggle('chat-thread-active', inThread);
    shell.classList.toggle('chat-split-view', split);
    get('private-list').hidden = !inList && !(split && inThread);
    get('select-thread').hidden = !(split && inList);
    get('thread').hidden = !inThread;
    updateContactSelection();
    updateLatestControl();
  }

  wideChat.addEventListener('change', () => {
    syncChatPanes();
    if (profile && view === 'private' && wideChat.matches) refreshPrivateContacts().catch(error => status(error.message));
  });

  function setView(next, contact = null) {
    const changed = next !== view || contact?.id !== peer?.id;
    if (changed && view === 'private') {
      stopRecording(true);
      drafts.set(peer?.id ?? '', {
        message: sendForm.elements.message.value, link: sendForm.elements.link.value,
        file: selected, review: sendForm.elements.review.checked, reply: replyTo,
        mentions: [...selectedMentions],
      });
    }
    if (view === 'statuses' && next !== 'statuses') {
      get('statuses').querySelectorAll('video').forEach(video => video.pause());
    }
    view = next;
    peer = contact;
    if (changed) {
      const draft = drafts.get(peer?.id ?? '');
      sendForm.elements.message.value = draft?.message || '';
      sendForm.elements.link.value = draft?.link || '';
      chooseFile(draft?.file ?? null, !!draft?.review);
      selectedMentions = new Map(draft?.mentions);
      pickReply(draft?.reply ?? null, false);
      showMentions(false);
      messageQuery = '';
      messageSearch.reset();
      messageSearch.hidden = true;
      get('search-toggle').setAttribute('aria-expanded', 'false');
      get('mute-settings').hidden = true;
      get('mute-toggle').setAttribute('aria-expanded', 'false');
      showLink(!!draft?.link);
      generation++;
      history = new Map();
      recordedReads = new Set();
      sendingReads = false;
      clearedAt = 0;
      messages.replaceChildren();
      older = false;
      loadingOlder = false;
      get('older').hidden = true;
      peopleSnapshot = '';
      directory = {search: null, items: [], next: null};
    }
    get('workspace').hidden = !profile;
    get('profile').hidden = view !== 'profile';
    get('people').hidden = view !== 'people';
    get('notices').hidden = view !== 'notices';
    get('statuses').hidden = view !== 'statuses';
    get('call-history').hidden = view !== 'call-history';
    get('settings').hidden = view !== 'settings';
    const inThread = view === 'private';
    syncChatPanes();
    status();
    get('thread-title').textContent = contact?.id === profile?.id && contact ? 'Kendime mesaj'
      : contact?.group ? contact.name : contact ? contact.company + ' · ' + contact.first_name : '';
    showActivity(get('thread-activity'), contact?.activity);
    get('room-profile').hidden = !contact || contact.group === true;
    get('group-details').hidden = !contact?.group;
    get('voice-call').hidden = !inThread;
    get('video-call').hidden = !inThread || (contact && contact.id === profile?.id);
    get('mute-toggle').hidden = !inThread;
    generalCall.refresh();
    const clearHistory = get('clear-history');
    clearHistory.hidden = !inThread;
    const clearLabel = 'Sohbeti benden sil';
    clearHistory.setAttribute('aria-label', clearLabel);
    clearHistory.title = clearLabel;
    document.querySelectorAll('.chat-tabs button').forEach(control => {
      control.setAttribute('aria-pressed', String(control.dataset.view === (view === 'private' ? 'private-list' : view)));
    });
    if (view === 'private-list' || (inThread && wideChat.matches)) refreshPrivateContacts().catch(error => status(error.message));
    if (view === 'people') refreshPeople().catch(error => status(error.message));
    if (view === 'notices') refreshNotices().catch(error => status(error.message));
    if (view === 'statuses') refreshStatuses().catch(error => status(error.message));
    if (view === 'call-history') refreshCallHistory().catch(error => status(error.message));
    if (view === 'settings') refreshSettings().catch(error => status(error.message));
    if (view === 'profile' && profile) refreshBackup().catch(error => status(error.message));
    if (view === 'private') refreshThread().catch(error => status(error.message));
  }

  async function refreshSettings() {
    const epoch = generation;
    const [{mode, blocked}, {friends}, {mutes}] = await Promise.all([
      api({view: 'settings'}), api({view: 'people'}), api({view: 'notification_mutes'})
    ]);
    if (view !== 'settings' || epoch !== generation) return;
    get('message-permission').elements.mode.value = mode;
    for (const control of get('settings-notifications').elements) {
      const {scope, kind} = control.dataset;
      if (!control.disabled) control.checked = Boolean(mutes[scope + '_' + kind]);
    }
    settingsPeople = {blocked, friends: friends.filter(user => user.status === 'friend')};
    renderSettingsPeople();
    const permissions = await Promise.all([['camera', 'Kamera'], ['microphone', 'Mikrofon'], ['notifications', 'Bildirimler']]
      .map(async ([name, label]) => {
        let state;
        try { state = (await navigator.permissions.query({name})).state; } catch {}
        return emptyList(label + ' — ' + ({granted: 'İzin verildi', denied: 'Engellendi', prompt: 'Kullanırken sorulur'}[state] || 'Cihaz ayarlarından kontrol edin'));
      }));
    if (epoch === generation) get('app-permissions').replaceChildren(...permissions);
  }

  let settingsPeople = {blocked: [], friends: []};
  function renderSettingsPeople() {
    const query = get('settings-search').value.trim().toLocaleLowerCase('tr-TR');
    const matches = user => [user.first_name, user.last_name, user.company].join(' ').toLocaleLowerCase('tr-TR').includes(query);
    const blocked = settingsPeople.blocked.filter(matches);
    get('settings-blocked-label').textContent = 'Engellediğim kişiler (' + settingsPeople.blocked.length + ')';
    get('settings-friends-label').textContent = 'Arkadaşlarım (' + settingsPeople.friends.length + ')';
    get('blocked-people').replaceChildren(...(blocked.length ? blocked.map(user => {
      const row = document.createElement('li');
      row.append(user.first_name + ' ' + user.last_name + ' ', button('Engeli kaldır', async () => {
        await api(null, {action: 'unblock', peer: user.id});
        await refreshSettings();
      }, true));
      return row;
    }) : [emptyList(query ? 'Aramayla eşleşen kişi yok.' : 'Engellenen kişi yok.')]));
    const list = settingsPeople.friends.filter(matches);
    get('settings-friends').replaceChildren(...(list.length ? list.map(user => {
      const row = document.createElement('li');
      row.append(person(user));
      return row;
    }) : [emptyList(query ? 'Aramayla eşleşen kişi yok.' : 'Henüz arkadaş eklenmedi.')]));
  }

  get('settings-search').addEventListener('input', renderSettingsPeople);
  get('settings-edit-profile').addEventListener('click', () => setView('profile'));
  for (const scope of ['status', 'avatar']) {
    get('settings-' + scope + '-privacy').addEventListener('click', () => showPrivacy(scope).catch(error => status(error.message)));
  }
  get('settings-notifications').addEventListener('change', async event => {
    const control = event.target;
    const {scope, kind} = control.dataset;
    if (!scope || !kind) return;
    const checked = control.checked;
    const message = get('settings-status');
    control.disabled = true;
    try {
      await api(null, {action: 'notification_mute', scope, kind, muted: checked});
      message.textContent = 'Bildirim ayarı kaydedildi.';
    } catch (error) {
      control.checked = !checked;
      message.textContent = error.message;
    } finally {
      control.disabled = false;
    }
  });

  get('message-permission').addEventListener('submit', async event => {
    event.preventDefault();
    const message = get('settings-status');
    try {
      await api(null, {action: 'message_permission', mode: event.currentTarget.elements.mode.value});
      message.textContent = 'Mesaj izni kaydedildi.';
    } catch (error) { message.textContent = error.message; }
  });

  async function updateProfile() {
    ({profile} = await api({view: 'profile'}));
    get('photo').hidden = !profile;
    get('backup-panel').hidden = !profile;
    get('photo-remove').hidden = !profile?.has_avatar;
    get('own-card').replaceChildren();
    if (profile) {
      get('own-card').append(person(profile));
      for (const field of ['company', 'first_name', 'last_name', 'city', 'district', 'shop_location', 'website']) {
        profileForm.elements[field].value = profile[field] || '';
      }
      voice.enable();
      generalCall.enable();
    }
  }

  function updateComposer() {
    sendButton.disabled = !profile || sending || !!recording || microphonePending || preparingPhoto;
    get('gallery').disabled = preparingPhoto || sending || !!recording;
    get('attach').disabled = preparingPhoto || sending || !!recording;
    if (recording) {
      const seconds = Math.floor((Date.now() - recording.started) / 1000);
      get('record-status').textContent = 'Kaydediliyor · ' +
        Math.floor(seconds / 60) + ':' + String(seconds % 60).padStart(2, '0');
    }
    get('record-status').hidden = !recording;
    recordButton.disabled = microphonePending || sending;
  }

  function parseLink(value) {
    if (/[\s\\]/.test(value)) return null;
    try {
      const parsed = new URL(/^[a-z][a-z0-9+.-]*:/i.test(value) ? value : 'https://' + value);
      if (parsed.protocol === 'https:' && parsed.hostname.includes('.')
          && !parsed.username && !parsed.password && !parsed.port) return parsed;
    } catch { /* Invalid URL. */ }
    return null;
  }

  function externalLink(value, card = false) {
    const parsed = parseLink(value);
    if (!parsed) return null;
    const link = document.createElement('a');
    link.href = parsed.href;
    if (card) {
      link.className = 'chat-link-card';
      const domain = document.createElement('strong');
      domain.textContent = parsed.hostname;
      const address = document.createElement('span');
      address.textContent = parsed.pathname + parsed.search + parsed.hash;
      const mark = document.createElement('span');
      mark.className = 'chat-link-mark';
      mark.textContent = '↗';
      mark.setAttribute('aria-hidden', 'true');
      link.append(mark, domain, address);
    } else {
      link.textContent = value;
    }
    if (!mobile) link.target = '_blank';
    link.rel = 'noopener noreferrer ugc';
    return link;
  }

  function appendAttachment(item, message) {
    const {attachment, link} = message;
    if (!attachment && !link) return;
    const panel = document.createElement('div');
    panel.className = 'chat-attachment';
    if (attachment) {
      const path = '/chat/attachment/' + encodeURIComponent(message.id);
      if (attachment.kind === 'image') {
        const image = document.createElement('img');
        image.loading = 'lazy';
        image.alt = attachment.name;
        image.src = path;
        panel.append(image);
      } else if (attachment.kind === 'audio') {
        const player = document.createElement('audio');
        player.controls = true;
        player.preload = 'none';
        player.src = path;
        panel.append(player);
      }
      const download = document.createElement('a');
      download.href = path + '?download=1';
      download.textContent = attachment.name + ' · İndir';
      panel.append(download);
      if (message.author.id === profile?.id) {
        panel.append(button('Gönderdiğim eki kaldır', async () => {
          if (!window.confirm('Bu ek sohbetten kaldırılacak. Devam edilsin mi?')) return;
          await api(null, {action: 'remove_attachment', message_id: message.id});
          await refreshThread();
          const cached = history.get(message.id);
          if (cached?.attachment) {
            delete cached.attachment;
            renderMessages();
          }
        }, true));
      }
    }
    if (link) {
      const anchor = externalLink(link, true);
      if (anchor) panel.append(anchor);
    }
    item.append(panel);
  }

  function appendMessageText(element, text) {
    let offset = 0;
    for (const match of text.matchAll(/(?:https:\/\/|\bwww\.)[^\s<>"']+/gi)) {
      const candidate = match[0].replace(/[.,!?);\]]+$/, '');
      const anchor = externalLink(candidate);
      if (!anchor) continue;
      element.append(text.slice(offset, match.index), anchor);
      offset = match.index + candidate.length;
    }
    element.append(text.slice(offset));
  }

  let readFrame = 0;
  function checkVisibleReads() {
    if (readFrame) return;
    readFrame = requestAnimationFrame(() => {
      readFrame = 0;
      recordVisibleReads();
    });
  }

  async function recordVisibleReads() {
    if (document.hidden || sendingReads || !profile || view !== 'private') return;
    const ids = visibleMessageIds(item => item.author.id !== profile.id && !recordedReads.has(item.id));
    if (!ids.length) return;
    const epoch = generation;
    sendingReads = true;
    try {
      await api(null, {action: 'mark_read', peer: peer?.id ?? '', message_ids: ids});
      if (epoch === generation) ids.forEach(id => recordedReads.add(id));
    } catch {
      // Retry on the next active refresh.
    } finally {
      if (epoch === generation) sendingReads = false;
    }
  }

  function visibleMessageIds(matches) {
    const bounds = messages.getBoundingClientRect();
    const top = Math.max(bounds.top, 0);
    const bottom = Math.min(bounds.bottom, window.innerHeight);
    const ids = [];
    for (const node of messages.children) {
      const item = history.get(node.dataset.id);
      if (!item || item.retracted || !matches(item)) continue;
      const rect = node.getBoundingClientRect();
      if (Math.min(rect.bottom, bottom) - Math.max(rect.top, top) >= Math.min(24, rect.height) && rect.height > 0) {
        ids.push(item.id);
      }
      if (ids.length === 60) break;
    }
    return ids;
  }

  function updateLatestControl() {
    latest.hidden = view !== 'private' || !!messageQuery ||
      messages.scrollHeight - messages.scrollTop - messages.clientHeight < 100;
  }

  latest.addEventListener('click', () => {
    messages.focus({preventScroll: true});
    messages.scrollTop = messages.scrollHeight;
    updateLatestControl();
  });

  messages.addEventListener('scroll', () => {
    updateLatestControl();
    checkVisibleReads();
  }, {passive: true});
  document.addEventListener('visibilitychange', checkVisibleReads);

  function renderMessages() {
    const bottom = messages.scrollHeight - messages.scrollTop - messages.clientHeight < 30;
    const oldTop = messages.scrollTop;
    if (!history.size) {
      const empty = document.createElement('li');
      empty.textContent = 'Henüz mesaj yok.';
      messages.replaceChildren(empty);
    } else {
      for (const node of [...messages.children]) {
        if (!history.has(node.dataset.id)) node.remove();
      }
      const existing = new Map([...messages.children].map(node => [node.dataset.id, node]));
      let index = 0;
      for (const message of history.values()) {
        let item = existing.get(message.id);
        const fingerprint = JSON.stringify(message);
        if (item?.dataset.state !== fingerprint) {
          const replacement = document.createElement('li');
          replacement.dataset.id = message.id;
          if (!item && bottom) replacement.classList.add('chat-message-new');
          replacement.dataset.state = fingerprint;
          replacement.classList.toggle('chat-own', message.author.id === profile?.id);
          replacement.classList.toggle('chat-erased', !!message.retracted);
          const time = document.createElement('time');
          time.className = 'chat-meta';
          time.dateTime = new Date(message.created).toISOString();
          const sentAt = new Date(message.created);
          time.textContent = sentAt.toDateString() === new Date().toDateString()
            ? shortClock.format(sentAt) : clock.format(sentAt);
          time.title = clock.format(sentAt);
          replacement.append(person(message.author));
          if (message.reply && !message.retracted) {
            const quote = document.createElement('blockquote');
            quote.className = 'chat-quote';
            quote.textContent = message.reply.retracted ? 'Geri alınan mesaja yanıt' :
              message.reply.author + ' · ' + (message.reply.body || 'Ek veya bağlantı');
            replacement.append(quote);
          }
          if (message.body || message.retracted) {
            const body = document.createElement('p');
            body.className = 'chat-body';
            if (message.retracted) body.textContent = 'Bu mesaj geri alındı.';
            else appendMessageText(body, message.body);
            replacement.append(body);
          }
          appendAttachment(replacement, message);
          const actions = document.createElement('div');
          actions.className = 'chat-line-actions';
          actions.append(time);
          replacement.append(actions);
          if (!message.retracted) {
            if (message.seen) {
              const seen = document.createElement('span');
              seen.className = 'chat-read-receipt';
              seen.textContent = 'Görüldü';
              actions.append(seen);
            }
            actions.append(button('Yanıtla', () => pickReply(message), true));
            if (message.author.id === profile?.id) actions.append(button('Geri al', async () => {
              if (!window.confirm('Mesaj herkes için geri alınacak. Devam edilsin mi?')) return;
              await api(null, {action: 'retract', message_id: message.id});
              const cached = history.get(message.id);
              if (cached) {
                if (messageQuery) history.delete(message.id);
                else history.set(message.id, {id: cached.id, author: cached.author, created: cached.created,
                  body: '', retracted: true});
                renderMessages();
              }
              await refreshThread();
            }, true));
            let swipe = null;
            replacement.addEventListener('pointerdown', event => {
              if (event.pointerType !== 'mouse' && !event.target.closest('.chat-person,button,a,audio,.chat-read-receipt')) {
                swipe = [event.clientX, event.clientY, event.pointerId];
                replacement.setPointerCapture(event.pointerId);
              }
            });
            replacement.addEventListener('pointercancel', () => { swipe = null; });
            replacement.addEventListener('pointerup', event => {
              if (swipe && swipe[2] === event.pointerId && event.clientX - swipe[0] > 48 &&
                  Math.abs(event.clientY - swipe[1]) < 32) pickReply(message);
              swipe = null;
            });
          }
          if (item) item.replaceWith(replacement);
          item = replacement;
        }
        if (messages.children[index] !== item) messages.insertBefore(item, messages.children[index] ?? null);
        index++;
      }
    }
    messages.scrollTop = bottom ? messages.scrollHeight : oldTop;
    updateLatestControl();
    get('older').hidden = !older;
    checkVisibleReads();
  }

  get('clear-history').addEventListener('click', async () => {
    const epoch = generation;
    const contact = peer?.id;
    if (!contact || !window.confirm('Bu sohbetin eski mesajları kendi geçmişinden silinsin mi?')) return;
    const control = get('clear-history');
    control.disabled = true;
    try {
      await api(null, {action: 'clear_private', peer: contact});
      if (epoch !== generation) return;
      history.clear();
      older = false;
      pickReply(null);
      renderMessages();
      await refreshThread();
      if (epoch === generation) status('Sohbet geçmişi temizlendi.');
    } catch (error) {
      if (epoch === generation) status(error.message);
    } finally {
      control.disabled = false;
    }
  });

  let threadRead = 0;
  async function refreshThread(before = '') {
    const epoch = generation;
    const requestId = ++threadRead;
    const watch = peer && !peer.group && visibleMessageIds(item => item.author.id === profile.id && !item.seen).join(',');
    const result = await api({view: 'messages', ...(peer ? {peer: peer.id} : {}),
      ...(before ? {before} : {}), ...(messageQuery ? {q: messageQuery} : {}), ...(watch ? {watch} : {})}).catch(error => {
      if (epoch === generation && ((peer?.group && error.status === 404) || error.status === 403)) setView('private-list');
      throw error;
    });
    if (epoch !== generation || requestId !== threadRead) return;
    if (Object.hasOwn(result, 'peer_activity')) showActivity(get('thread-activity'), result.peer_activity);
    const previous = JSON.stringify([...history.values()]);
    const oldHeight = messages.scrollHeight;
    const oldTop = messages.scrollTop;
    const oldOlder = older;
    if ((result.cleared ?? 0) !== clearedAt) {
      clearedAt = result.cleared ?? 0;
      history.clear();
      older = false;
      pickReply(null);
      if (before) return refreshThread();
    }
    if (before || !history.size) older = result.older;
    const combined = messageQuery && !before ? result.messages :
      [...(before ? result.messages : history.values()), ...(before ? history.values() : result.messages)];
    combined.sort((a, b) => a.created - b.created || a.id.localeCompare(b.id));
    const retracted = new Set(result.retracted || []);
    const excluded = new Set(result.excluded);
    const seen = new Set(result.seen || []);
    history = new Map(combined.filter(item => !excluded.has(item.author.id) && (!messageQuery || !retracted.has(item.id))).map(item => {
      if (retracted.has(item.id)) {
        return [item.id, {id: item.id, author: item.author, created: item.created, body: '', retracted: true}];
      }
      if (item.reply && excluded.has(item.reply.author_id)) item = {...item, reply: undefined};
      if (item.reply && retracted.has(item.reply.id)) {
        item = {...item, reply: {...item.reply, body: '', retracted: true}};
      }
      if (seen.has(item.id) && !item.retracted && !item.seen) item = {...item, seen: true};
      return [item.id, item];
    }));
    if (previous !== JSON.stringify([...history.values()]) || !messages.childElementCount || oldOlder !== older) renderMessages();
    if (before) messages.scrollTop = oldTop + messages.scrollHeight - oldHeight;
    updateLatestControl();
    checkVisibleReads();
  }

  get('private-people').addEventListener('click', () => setView('people'));
  get('empty-people').addEventListener('click', () => setView('people'));

  function openThreadFromList(contact) {
    setView('private', contact);
    if (!wideChat.matches) get('thread-title').focus({preventScroll: true});
  }
  let privateRead = 0;
  let privateSnapshot = '';

  async function refreshPrivateContacts() {
    const epoch = generation;
    const request = ++privateRead;
    const {friends, groups, previews = {}} = await api({view: 'private_contacts'});
    if (epoch !== generation || request !== privateRead) return;
    const snapshot = JSON.stringify([profile.id, friends, groups, previews]);
    if (snapshot === privateSnapshot) return;
    privateSnapshot = snapshot;
    get('groups').replaceChildren(...groups.map(group => {
      const item = document.createElement('li');
      item.dataset.filterName = group.name;
      const open = button('', () => openThreadFromList(group));
      open.className = 'chat-private-entry chat-group-entry';
      open.dataset.peer = group.id;
      open.classList.toggle('chat-community-entry', group.community === true);
      const icon = document.createElement(group.has_avatar ? 'img' : 'span');
      icon.className = 'chat-avatar chat-group-avatar';
      if (group.has_avatar) {
        icon.alt = '';
        icon.src = '/chat/group-avatar/' + group.id.slice(6) + '?v=' + group.updated;
      } else {
        icon.setAttribute('aria-hidden', 'true');
        icon.textContent = group.community ? 'PX' : '●●';
      }
      const label = document.createElement('span');
      const name = document.createElement('strong');
      name.textContent = group.name;
      const type = document.createElement('small');
      type.className = 'chat-group-type';
      type.textContent = group.community ? 'Tüm kayıtlı üyeler · Grup sohbeti' : 'Grup sohbeti';
      label.append(name, type);
      open.append(icon, label);
      item.append(open);
      if (group.edit_photo) item.append(button('Grup fotoğrafı', async () => openGroupDialog((await api({view: 'group', peer: group.id})).group), true));
      return item;
    }));
    const list = get('private-contacts');
    list.replaceChildren();
    get('private-empty').hidden = friends.length > 0;
    const users = [profile, ...friends].sort((first, second) =>
      (previews[second.id]?.created || 0) - (previews[first.id]?.created || 0));
    for (const user of users) {
      const item = document.createElement('li');
      const own = user.id === profile.id;
      const title = own ? 'Kendime mesaj' : user.company + ' · ' + user.first_name;
      item.dataset.filterName = title;
      const open = button(title, () => openThreadFromList(user));
      open.className = 'chat-private-entry';
      open.dataset.peer = user.id;
      const identity = person(user, false, true);
      const avatar = identity.firstElementChild;
      const details = identity.querySelector('.chat-person-button');
      if (own) details.textContent = title;
      else appendActivity(details, user.activity);
      details.removeAttribute('aria-label');
      const preview = previews[user.id];
      if (preview) {
        const summary = document.createElement('span');
        summary.className = 'chat-private-preview';
        const attachmentLabels = {image: 'Fotoğraf', audio: 'Ses kaydı', document: 'Belge'};
        const message = preview.text.replace(/\s+/g, ' ').trim() ||
          attachmentLabels[preview.attachment] || (preview.link ? 'Bağlantı' : '');
        summary.textContent = (preview.own ? 'Sen: ' : '') + message;
        details.append(summary);
        const time = document.createElement('time');
        time.className = 'chat-private-time chat-meta';
        const sentAt = new Date(preview.created);
        time.dateTime = sentAt.toISOString();
        time.textContent = sentAt.toDateString() === new Date().toDateString() ?
          shortClock.format(sentAt) : shortDate.format(sentAt);
        identity.append(time);
      }
      item.classList.add('chat-private-person-row');
      item.append(avatar);
      open.replaceChildren(identity);
      item.append(open);
      list.append(item);
    }
    filterContacts();
    updateContactSelection();
  }

  function filterContacts() {
    const query = get('contact-filter').value.trim().toLocaleLowerCase('tr-TR');
    const entries = [...get('groups').children, ...get('private-contacts').children];
    for (const entry of entries) {
      entry.hidden = !entry.dataset.filterName.toLocaleLowerCase('tr-TR').includes(query);
    }
    get('filter-empty').hidden = !query || entries.some(entry => !entry.hidden);
  }

  get('contact-filter').addEventListener('input', filterContacts);
  get('thread-back').addEventListener('click', () => {
    setView('private-list');
    get('contact-filter').focus({preventScroll: true});
  });

  const groupDialog = get('group-dialog');
  const groupForm = get('group-form');
  const groupSearch = get('group-search');
  const groupMembers = get('group-members');
  const groupCandidates = get('group-candidates');
  const groupMore = get('group-more');
  const selectedGroupMembers = new Map();
  let editingGroup = null;
  let groupOffset = null;
  let groupQuery = '';
  let groupSearchVersion = 0;

  async function groupOperation(action) {
    get('group-status').textContent = '';
    try { await action(); } catch (error) { get('group-status').textContent = error.message; }
  }

  function memberRow(user, actionLabel, action) {
    const row = document.createElement('li');
    row.append(person(user, false, true));
    if (user.creator) row.append('Grup yöneticisi');
    if (actionLabel) {
      const control = document.createElement('button');
      control.type = 'button';
      control.className = 'access-secondary';
      control.textContent = actionLabel;
      control.addEventListener('click', async () => {
        control.disabled = true;
        await groupOperation(action);
        if (row.dataset.member) updateGroupCandidate(control, row.dataset.member);
        else control.disabled = false;
      });
      row.append(control);
    }
    return row;
  }

  function renderGroupMembers() {
    const users = editingGroup?.members ?? [...selectedGroupMembers.values()];
    groupMembers.replaceChildren(...users.map(user => memberRow(user,
      !editingGroup || (editingGroup.manage && (!user.creator || profile.admin)) ? 'Çıkar' : '', async () => {
        if (editingGroup) {
          ({group: editingGroup} = await api(null, {action: 'group_remove', peer: editingGroup.id, member: user.id}));
        } else selectedGroupMembers.delete(user.id);
        renderGroupMembers();
      })));
    for (const row of groupCandidates.children) {
      updateGroupCandidate(row.querySelector('button'), row.dataset.member);
    }
  }

  function updateGroupCandidate(control, member) {
    const added = editingGroup ? editingGroup.members.some(user => user.id === member)
      : selectedGroupMembers.has(member);
    control.disabled = added;
    control.textContent = added ? 'Eklendi' : 'Ekle';
    control.classList.toggle('chat-member-added', added);
  }

  async function searchGroupMembers(more = false) {
    const version = ++groupSearchVersion;
    if (!more) {
      groupQuery = groupSearch.elements.q.value.trim();
      groupCandidates.replaceChildren();
      groupMore.hidden = true;
    }
    const result = await api({view: 'people', mentions: '1', q: groupQuery, offset: more ? groupOffset : 0});
    if (version !== groupSearchVersion || !groupDialog.open) return;
    groupOffset = result.next_offset;
    for (const user of result.directory) {
      const row = memberRow(user, 'Ekle', async () => {
        if (editingGroup) {
          ({group: editingGroup} = await api(null, {action: 'group_add', peer: editingGroup.id, member: user.id}));
        } else selectedGroupMembers.set(user.id, user);
        renderGroupMembers();
      });
      row.dataset.member = user.id;
      updateGroupCandidate(row.querySelector('button'), user.id);
      groupCandidates.append(row);
    }
    groupMore.hidden = groupOffset === null;
    if (!groupCandidates.children.length) get('group-status').textContent = 'Kullanıcı bulunamadı.';
  }

  async function openGroupDialog(group = null) {
    editingGroup = group;
    selectedGroupMembers.clear();
    groupForm.reset();
    groupSearch.reset();
    groupCandidates.replaceChildren();
    groupMore.hidden = true;
    get('group-dialog-title').textContent = group?.name ?? 'Grup kur';
    get('group-status').textContent = '';
    groupForm.hidden = groupSearch.hidden = !!group && !group.manage;
    const photo = get('group-photo');
    photo.reset();
    photo.hidden = !group?.edit_photo;
    get('group-remove-photo').hidden = !group?.manage || !group.has_avatar;
    groupForm.elements.name.value = group?.name ?? '';
    renderGroupMembers();
    groupDialog.showModal();
    if (!groupSearch.hidden) await groupOperation(() => searchGroupMembers());
  }

  get('group-photo').addEventListener('submit', event => {
    event.preventDefault();
    const form = event.currentTarget;
    const selectedGroup = editingGroup;
    const file = form.elements.photo.files[0];
    if (!selectedGroup?.edit_photo || (!file && !form.elements.removePhoto.checked)) return;
    const save = form.querySelector('button');
    if (save.disabled) return;
    save.disabled = true;
    groupOperation(async () => {
      const image = file ? await scaledImage(file) : '';
      const {group} = await api(null, {action: 'group_photo', peer: selectedGroup.id, image});
      editingGroup = group;
      form.reset();
      get('group-status').textContent = 'Grup profil fotoğrafı güncellendi.';
      if (view === 'private-list') await refreshPrivateContacts();
    }).finally(() => { save.disabled = false; });
  });

  get('group-create').addEventListener('click', () => openGroupDialog());
  get('group-details').addEventListener('click', () => {
    const contact = peer;
    api({view: 'group', peer: contact.id}).then(({group}) => {
      if (peer?.id === contact.id && !groupDialog.open) return openGroupDialog(group);
    }).catch(error => status(error.message));
  });
  groupDialog.addEventListener('close', () => { groupSearchVersion++; });
  groupSearch.addEventListener('submit', event => {
    event.preventDefault();
    groupOperation(() => searchGroupMembers());
  });
  groupMore.addEventListener('click', () => groupOperation(() => searchGroupMembers(true)));
  groupForm.addEventListener('submit', event => {
    event.preventDefault();
    const save = groupForm.querySelector('button[type=submit]');
    if (save.disabled) return;
    save.disabled = true;
    groupOperation(async () => {
      const fields = groupForm.elements;
      const current = editingGroup;
      const data = {action: current ? 'group_edit' : 'group_create', name: fields.name.value,
        ...(current ? {peer: current.id} : {members: [...selectedGroupMembers.keys()]})};
      if (fields.photo.files.length) data.image = await scaledImage(fields.photo.files[0]);
      else if (fields.removePhoto.checked) data.image = '';
      const {group} = await api(null, data);
      groupDialog.close();
      setView('private', group);
    }).finally(() => { save.disabled = false; });
  });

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
      const identity = person(user);
      appendActivity(identity.querySelector('.chat-person-button'), user.activity);
      item.append(identity);
      for (const [title, action] of relationLabels[user.status]) {
        if (action === 'chat' && user.chat_available === false) continue;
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

  const peopleTab = document.querySelector('[data-view="people"]');
  const pendingLink = get('pending-link');
  pendingLink.addEventListener('click', () => setView('people'));
  let badgePending = false;

  function renderFriendBadge(count) {
    const badge = get('friend-badge');
    const summary = get('request-summary');
    badge.hidden = summary.hidden = pendingLink.hidden = count < 1;
    pendingLink.setAttribute('aria-label', count + ' bekleyen arkadaşlık isteğini göster');
    summary.textContent = count ? count + ' arkadaşlık isteğin bekliyor.' : '';
    if (count) peopleTab.setAttribute('aria-label', 'Kişiler, ' + count + ' bekleyen arkadaşlık isteği');
    else peopleTab.removeAttribute('aria-label');
  }

  async function refreshFriendBadge() {
    if (!profile || badgePending || document.hidden) return;
    badgePending = true;
    try {
      const result = await api({view: 'friend_requests'});
      renderFriendBadge(result.pending);
    } finally { badgePending = false; }
  }

  let peopleRead = 0;
  async function refreshPeople(loadMore = false) {
    const epoch = generation;
    const requestId = ++peopleRead;
    const search = searchForm.elements.q.value.trim();
    const sameSearch = directory.search === search;
    if (loadMore && (!sameSearch || directory.next === null)) return;
    const offset = loadMore ? directory.next : 0;
    const result = await api({view: 'people', q: search, offset});
    if (epoch !== generation || requestId !== peopleRead) return;
    renderFriendBadge(result.friends.filter(user => user.status === 'received').length);
    const relations = new Map(result.friends.map(user => [user.id, user]));
    const head = new Map(result.directory.map(user => [user.id, user]));
    if (loadMore) {
      const merged = new Map(directory.items.map(user => [user.id, relations.get(user.id) || user]));
      for (const [id, user] of head) merged.set(id, user);
      directory = {search, items: [...merged.values()], next: result.next_offset ?? null};
    } else if (sameSearch && directory.items.length > 50) {
      const order = [...head.values(), ...directory.items.slice(50).filter(user => !head.has(user.id))
        .map(user => relations.get(user.id) || {...user, status: 'none'})];
      directory = {search, items: order, next: directory.next};
    } else {
      directory = {search, items: result.directory, next: result.next_offset ?? null};
    }
    get('directory-more').hidden = directory.next === null;
    const snapshot = JSON.stringify([result.friends, directory.items]);
    if (snapshot === peopleSnapshot) return;
    peopleSnapshot = snapshot;
    renderPeople(get('friends'), result.friends, 'Henüz arkadaşın veya arkadaşlık isteğin yok.');
    renderPeople(get('directory'), directory.items, 'Aramana uyan kullanıcı bulunamadı.');
  }

  get('directory-more').addEventListener('click', async () => {
    if (morePending) return;
    morePending = true;
    get('directory-more').disabled = true;
    try { await refreshPeople(true); } catch (error) { status(error.message); }
    finally {
      morePending = false;
      get('directory-more').disabled = false;
    }
  });

  function backupInfo(result) {
    const date = epoch => epoch ? backupClock.format(new Date(epoch * 1000)) : 'Henüz alınmadı';
    get('backup-info').textContent = 'Günlük yedek · ' + date(result.daily) +
      ' | Elle alınan yedek · ' + date(result.manual) + ' | Yedeklenen mesaj · ' + result.count;
  }

  let backupRequest = 0;
  async function refreshBackup() {
    const revision = ++backupRequest;
    const result = await api({view: 'backup'});
    if (revision === backupRequest) backupInfo(result);
  }

  async function runBackup(action) {
    const revision = ++backupRequest;
    get('backup-now').disabled = true;
    get('backup-restore').disabled = true;
    status();
    try {
      const result = await api(null, {action});
      if (revision === backupRequest) backupInfo(result);
      status(action === 'backup_create' ? 'Sohbet yedeğin güncellendi.' :
        result.restored ? result.restored + ' eksik mesaj geri yüklendi.' : 'Sohbet geçmişin güncel.');
    } catch (error) {
      status(error.message);
    } finally {
      get('backup-now').disabled = false;
      get('backup-restore').disabled = false;
    }
  }
  get('backup-now').addEventListener('click', () => runBackup('backup_create'));
  get('backup-restore').addEventListener('click', () => runBackup('backup_restore'));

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
    const canvas = await photoCanvas(file, 480, '#182e3a');
    return canvas.toDataURL('image/jpeg', 0.88);
  }

  async function photoCanvas(file, maxSide, background) {
    const url = URL.createObjectURL(file);
    try {
      const image = new Image();
      image.src = url;
      await image.decode();
      if (!image.naturalWidth || !image.naturalHeight || image.naturalWidth * image.naturalHeight > 80_000_000) {
        throw new Error('Fotoğraf boyutu desteklenmiyor.');
      }
      const canvas = document.createElement('canvas');
      const scale = Math.min(1, maxSide / Math.max(image.naturalWidth, image.naturalHeight));
      canvas.width = Math.max(1, Math.round(image.naturalWidth * scale));
      canvas.height = Math.max(1, Math.round(image.naturalHeight * scale));
      const paint = canvas.getContext('2d');
      paint.fillStyle = background;
      paint.fillRect(0, 0, canvas.width, canvas.height);
      paint.drawImage(image, 0, 0, canvas.width, canvas.height);
      return canvas;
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

  const statusForm = get('status-form');
  const callLabels = {
    ringing: 'Çalıyor', active: 'Devam ediyor', finished: 'Tamamlandı',
    declined: 'Reddedildi', ended: 'Cevaplanmadı', missed: 'Cevaplanmadı',
  };

  function emptyList(label) {
    const item = document.createElement('li');
    item.className = 'chat-meta';
    item.textContent = label;
    return item;
  }

  const statusComposer = get('status-composer');
  const statusViewer = get('status-viewer');
  const viewerContent = get('status-viewer-content');
  let statusFile = null;
  let statusPreviewUrl = '';
  let publishingStatus = false;
  let statusFilter = 'all';
  let shownStatus = null;
  let currentPlaylist = [];

  function updateStatusText() {
    const text = statusForm.elements.text.value;
    get('status-length').textContent = text.length + ' / ' + statusForm.elements.text.maxLength;
    const preview = get('status-text-preview');
    preview.textContent = text.trim();
    preview.hidden = !!statusFile || !preview.textContent;
  }

  function filterStatusCards() {
    const list = get('friend-statuses');
    for (const item of list.querySelectorAll('[data-status-card]')) {
      item.hidden = statusFilter === 'new' && item.dataset.unseen !== 'true';
    }
    list.querySelector('.chat-status-filter-empty')?.remove();
    if (statusFilter === 'new' && !list.querySelector('[data-status-card]:not([hidden])')) {
      const placeholder = emptyList('Yeni durum yok.');
      placeholder.className = 'chat-status-filter-empty';
      list.append(placeholder);
      const empty = list.querySelector('.chat-status-empty');
      if (empty) empty.hidden = true;
    } else {
      const empty = list.querySelector('.chat-status-empty');
      if (empty) empty.hidden = false;
    }
    get('status-all').setAttribute('aria-pressed', String(statusFilter === 'all'));
    get('status-new-only').setAttribute('aria-pressed', String(statusFilter === 'new'));
  }

  get('status-all').onclick = () => { statusFilter = 'all'; filterStatusCards(); };
  get('status-new-only').onclick = () => { statusFilter = 'new'; filterStatusCards(); };
  statusForm.elements.text.addEventListener('input', updateStatusText);

  function displayStatusMedia(src, video, label) {
    const media = document.createElement(video ? 'video' : 'img');
    media.className = 'chat-status-media';
    media.src = src;
    if (video) {
      media.controls = true;
      media.playsInline = true;
      media.preload = 'metadata';
      media.setAttribute('aria-label', label);
    } else media.alt = label;
    return media;
  }

  function setStatusFile(file) {
    const preview = get('status-preview');
    preview.replaceChildren();
    if (statusPreviewUrl) URL.revokeObjectURL(statusPreviewUrl);
    statusFile = file;
    statusPreviewUrl = file ? URL.createObjectURL(file) : '';
    get('status-attachment').hidden = !file;
    if (file) preview.append(displayStatusMedia(statusPreviewUrl,
      file.type.startsWith('video/') || /\.(mp4|mov|webm)$/i.test(file.name), 'Durum önizlemesi'));
    updateStatusText();
  }

  function composeStatus(kind) {
    if (!statusComposer.open) statusComposer.showModal();
    if (kind === 'text') statusForm.elements.text.focus();
    else statusForm.elements[kind].click();
  }
  for (const kind of ['photo', 'video']) {
     get('status-pick-' + kind).addEventListener('click', () => composeStatus(kind));
    const field = statusForm.elements[kind];
    field.addEventListener('change', () => {
      if (field.files[0]) setStatusFile(field.files[0]);
      field.value = '';
      get('status-compose-error').textContent = '';
    });
  }
  get('status-new').addEventListener('click', () => composeStatus('text'));
  get('status-pick-text').addEventListener('click', () => composeStatus('text'));
  get('status-clear-media').addEventListener('click', () => setStatusFile(null));
  statusComposer.addEventListener('cancel', event => {
    if (publishingStatus) event.preventDefault();
  });
  statusComposer.addEventListener('close', () => {
    statusForm.reset();
    setStatusFile(null);
    get('status-compose-error').textContent = '';
  });
  statusViewer.addEventListener('close', () => {
    statusOpenRequest++;
    shownStatus = null;
    currentPlaylist = [];
    viewerContent.replaceChildren();
    get('status-viewer-navigation').hidden = true;
  });

  function moveStatus(delta) {
    const next = currentPlaylist.indexOf(shownStatus) + delta;
    if (currentPlaylist[next]) openStatus(currentPlaylist[next], currentPlaylist).catch(error => status(error.message));
  }

  get('status-previous').onclick = () => moveStatus(-1);
  get('status-next').onclick = () => moveStatus(1);

  let statusOpenRequest = 0;
  async function openStatus(entry, playlist=null) {
    const request = ++statusOpenRequest;
    const epoch = generation;
    const {status: content} = await api(null, {action: 'status_open', author: entry.author.id, created: entry.created});
    if (epoch !== generation || request !== statusOpenRequest) return;
    currentPlaylist = playlist || (entry.author.id === profile.id ? [entry] :
      [...activeStatuses.values()].filter(item => item.author.id !== profile.id &&
        (statusFilter !== 'new' || !item.seen || item.author.id === entry.author.id)));
    let index = currentPlaylist.findIndex(item => item.author.id === entry.author.id && item.created === entry.created);
    if (index < 0) {
      currentPlaylist = [entry, ...currentPlaylist.filter(item => item.author.id !== entry.author.id)];
      index = 0;
    }
    shownStatus = currentPlaylist[index];
    get('status-viewer-navigation').hidden = currentPlaylist.length<2;
    get('status-previous').disabled = index===0;
    get('status-next').disabled = index===currentPlaylist.length-1;
    get('status-viewer-position').textContent = (index+1)+' / '+currentPlaylist.length;
    get('status-viewer-title').textContent = entry.author.id === profile.id ? 'Durumum' : entry.author.first_name;
    viewerContent.replaceChildren();
    if (content.media) viewerContent.append(displayStatusMedia(
      '/chat/status-media/' + encodeURIComponent(content.media.id), content.media.mime === 'video/mp4',
      content.media.mime === 'video/mp4' ? 'Durum videosu' : 'Durum fotoğrafı'));
    if (content.body) {
      const text = document.createElement('p');
      text.className = 'chat-status-text';
      text.textContent = content.body;
      viewerContent.append(text);
    }
    if (!statusViewer.open) statusViewer.showModal();
    await refreshStatuses();
  }

  async function openStatusViewers(entry) {
    const epoch = generation;
    const {viewers} = await api({view: 'status_viewers', created: entry.created});
    if (epoch !== generation) return;
    get('status-viewer-title').textContent = 'Görenler (' + viewers.length + ')';
    const list = document.createElement('ul');
    list.className = 'chat-list chat-status-viewers';
    for (const viewer of viewers) {
      const item = document.createElement('li');
      item.append(person(viewer, false));
      const time = document.createElement('time');
      time.className = 'chat-meta';
      time.dateTime = new Date(viewer.viewed).toISOString();
      time.textContent = clock.format(viewer.viewed);
      item.append(time);
      list.append(item);
    }
    if (!viewers.length) list.append(emptyList('Durumunu henüz kimse açmadı.'));
    viewerContent.replaceChildren(list);
    statusViewer.showModal();
  }

  let statusesSnapshot = '';
  let statusesRequest = 0;
  async function refreshStatuses() {
    const viewer = profile?.id;
    if (!viewer) return;
    const request = ++statusesRequest;
    const {statuses} = await api({view: 'statuses'});
    if (viewer !== profile?.id || request !== statusesRequest) return;
    activeStatuses = new Map(statuses.map(entry => [entry.author.id, entry]));
    document.querySelectorAll('[data-status-author]').forEach(reflectStatus);
    if (view !== 'statuses') return;
    const snapshot = JSON.stringify(statuses);
    if (snapshot === statusesSnapshot) return;
    statusesSnapshot = snapshot;
    const ownItems = [];
    const friendItems = [];
    for (const entry of statuses) {
      const own = entry.author.id === profile.id;
      const item = document.createElement('li');
      item.dataset.statusCard = '';
      item.dataset.unseen = String(!own&&!entry.seen);
      const open = button('', () => openStatus(entry), true);
      open.className = 'chat-status-entry';
      open.setAttribute('aria-label', own ? 'Durumumu görüntüle' : entry.author.first_name + ' · Durumu görüntüle');
      open.classList.toggle('chat-status-unseen', !own && !entry.seen);
      const identity = person(entry.author, false);
      const label = identity.querySelector('.chat-person-button');
      if (own) label.textContent = 'Durumum';
      const time = document.createElement('time');
      time.className = 'chat-meta';
      time.dateTime = new Date(entry.created).toISOString();
      const type = entry.media_kind === 'video/mp4' ? 'Video' : entry.media_kind ? 'Fotoğraf' : 'Yazı';
      time.textContent = type + ' · ' + clock.format(entry.created);
      label.append(time);
      open.append(identity);
      item.append(open);
      if (own) {
        const tools = document.createElement('div');
        tools.className = 'chat-status-tools';
        tools.append(button('Görenler', () => openStatusViewers(entry), true),
          button('Durumu kaldır', async () => {
            await api(null, {action: 'status_remove'});
            await refreshStatuses();
          }, true));
        item.append(tools);
        ownItems.push(item);
      } else friendItems.push(item);
    }
    if (!ownItems.length) ownItems.push(emptyList('Henüz durum paylaşmadın.'));
    if (!friendItems.length) {
      const empty = emptyList('Arkadaşların henüz durum paylaşmadı.');
      empty.className = 'chat-status-empty';
      friendItems.push(empty);
    }
    get('own-status').replaceChildren(...ownItems);
    get('friend-statuses').replaceChildren(...friendItems);
    filterStatusCards();
  }

  statusForm.addEventListener('submit', async event => {
    event.preventDefault();
    if (publishingStatus) return;
    const text = statusForm.elements.text.value;
    const error = get('status-compose-error');
    error.textContent = '';
    if (!statusFile && !text.trim()) {
      error.textContent = 'Bir fotoğraf veya video seç ya da durum metni yaz.';
      return;
    }
    const controls = [...statusComposer.querySelectorAll('button,input,textarea')];
    publishingStatus = true;
    error.textContent = 'Durum hazırlanıyor…';
    controls.forEach(control => { control.disabled = true; });
    try {
      const media = statusFile ? await encodeStatusMedia(statusFile) : null;
      await api(null, {action: 'status_publish', text, media});
      statusComposer.close();
      await refreshStatuses();
    } catch (problem) {
      if (statusComposer.open) error.textContent = problem.message;
      else status(problem.message);
    } finally {
      publishingStatus = false;
      controls.forEach(control => { control.disabled = false; });
    }
  });

  const privacyDialog = get('privacy-dialog');
  const privacyForm = get('privacy-form');
  const privacyModes = {
    status: [['friends', 'Arkadaşlarım'], ['except', 'Seçtiklerim hariç arkadaşlarım'],
      ['only', 'Yalnızca seçtiğim arkadaşlarım']],
    avatar: [['everyone', 'Herkes'], ['friends', 'Arkadaşlarım'], ['except', 'Seçtiklerim hariç herkes'],
      ['only', 'Yalnızca seçtiklerim'], ['nobody', 'Hiç kimse']],
  };
  const privacySelected = new Map();
  let privacyScope = '';
  let privacyRequest = 0;
  let privacyPeople = [];
  let privacyFriends = [];
  let privacyOffset = null;
  let privacyTimer = 0;
  let savingPrivacy = false;

  function privacyUsesSelection() {
    return ['except', 'only'].includes(privacyForm.elements.mode.value);
  }

  function renderPrivacyPeople() {
    const query = privacyForm.elements.search.value.trim().toLocaleLowerCase('tr-TR');
    const items = new Map();
    for (const candidate of [...privacySelected.values(), ...privacyPeople]) {
      if (privacyScope !== 'status' || (candidate.first_name + ' ' + candidate.company)
        .toLocaleLowerCase('tr-TR').includes(query)) items.set(candidate.id, candidate);
    }
    const list = get('privacy-people');
    const rows = [];
    for (const candidate of items.values()) {
      const item = document.createElement('li');
      const name = document.createElement('label');
      const check = document.createElement('input');
      check.type = 'checkbox';
      check.checked = privacySelected.has(candidate.id);
      check.addEventListener('change', () => {
        if (check.checked) privacySelected.set(candidate.id, candidate);
        else privacySelected.delete(candidate.id);
        get('privacy-selected').textContent = privacySelected.size + ' kişi seçildi';
      });
      name.append(check, candidate.first_name + ' · ' + candidate.company);
      item.append(name);
      rows.push(item);
    }
    list.replaceChildren(...(rows.length ? rows : [emptyList('Kişi bulunamadı.')]));
    get('privacy-selected').textContent = privacySelected.size + ' kişi seçildi';
    get('privacy-more').hidden = privacyOffset === null;
  }

  async function searchPrivacyPeople(more = false) {
    const request = ++privacyRequest;
    const error = get('privacy-error');
    error.textContent = '';
    try {
      if (privacyScope === 'status') {
        privacyPeople = privacyFriends;
        privacyOffset = null;
      } else {
        const {directory, next_offset} = await api({view: 'people',
          q: privacyForm.elements.search.value.trim(), offset: more ? privacyOffset : 0});
        if (request !== privacyRequest || !privacyDialog.open) return;
        privacyPeople = more ? [...privacyPeople, ...directory] : directory;
        privacyOffset = next_offset;
      }
      renderPrivacyPeople();
    } catch (problem) {
      if (request === privacyRequest) error.textContent = problem.message;
    }
  }

  async function showPrivacy(scope) {
    const [settings, contacts] = await Promise.all([api({view: 'privacy', scope}),
      scope === 'status' ? api({view: 'people'}) : null]);
    privacyScope = scope;
    privacyFriends = contacts ? contacts.friends.filter(friend => friend.status === 'friend') : [];
    privacySelected.clear();
    for (const candidate of settings.selected) privacySelected.set(candidate.id, candidate);
    privacyPeople = [];
    privacyOffset = null;
    get('privacy-title').textContent = scope === 'status' ? 'Durum gizliliği' : 'Profil fotoğrafı gizliliği';
    privacyForm.elements.mode.replaceChildren(...privacyModes[scope].map(([value, label]) => new Option(label, value)));
    privacyForm.elements.mode.value = settings.mode;
    privacyForm.elements.search.value = '';
    get('privacy-error').textContent = '';
    get('privacy-picker').hidden = !privacyUsesSelection();
    privacyDialog.showModal();
    if (privacyUsesSelection()) await searchPrivacyPeople();
  }

  get('status-privacy').addEventListener('click', () => showPrivacy('status').catch(problem => status(problem.message)));
  get('avatar-privacy').addEventListener('click', () => showPrivacy('avatar').catch(problem => status(problem.message)));
  privacyForm.elements.mode.addEventListener('change', () => {
    get('privacy-picker').hidden = !privacyUsesSelection();
    if (privacyUsesSelection()) searchPrivacyPeople();
  });
  privacyForm.elements.search.addEventListener('input', () => {
    clearTimeout(privacyTimer);
    privacyRequest++;
    privacyTimer = setTimeout(searchPrivacyPeople, 200);
  });
  get('privacy-more').addEventListener('click', () => {
    if (privacyOffset !== null) searchPrivacyPeople(true);
  });
  privacyDialog.addEventListener('close', () => {
    privacyRequest++;
    clearTimeout(privacyTimer);
  });
  privacyDialog.addEventListener('cancel', event => {
    if (savingPrivacy) event.preventDefault();
  });
  privacyForm.addEventListener('submit', async event => {
    event.preventDefault();
    if (savingPrivacy) return;
    savingPrivacy = true;
    const controls = [...privacyDialog.querySelectorAll('button,input,select')];
    controls.forEach(control => { control.disabled = true; });
    try {
      await api(null, {action: 'privacy_save', scope: privacyScope, mode: privacyForm.elements.mode.value,
        people: [...privacySelected.keys()]});
      privacyDialog.close();
      status('Gizlilik ayarları kaydedildi.');
    } catch (problem) {
      get('privacy-error').textContent = problem.message;
    } finally {
      savingPrivacy = false;
      controls.forEach(control => { control.disabled = false; });
    }
  });

  let callsRequest = 0;
  let callsSnapshot = '';
  async function refreshCallHistory() {
    const epoch = generation;
    const request = ++callsRequest;
    const {entries} = await api({view: 'call_history'});
    if (epoch !== generation || request !== callsRequest || view !== 'call-history') return;
    const snapshot = JSON.stringify(entries);
    if (snapshot === callsSnapshot) return;
    callsSnapshot = snapshot;
    get('call-history-list').replaceChildren(...(entries.length ? entries.map(entry => {
      const row = document.createElement('li');
      row.className = 'chat-call-entry';
      const detail = document.createElement('div');
      const name = document.createElement('strong');
      name.textContent = entry.company + ' · ' + entry.name;
      const meta = document.createElement('div');
      meta.className = 'chat-meta';
      const direction = entry.incoming ? 'Gelen' : 'Giden';
      const type = entry.video === null ? 'arama' : entry.video ? 'görüntülü arama' : 'sesli arama';
      meta.textContent = direction + ' ' + type + ' · ' + (callLabels[entry.status] || '') +
        ' · ' + clock.format(entry.created);
      detail.append(name, meta);
      const open = button('', async () => {
        if (!confirm('Bu arama kaydı geçmişinden silinsin mi?')) return;
        open.disabled = true;
        try {
          await api(null, {action: 'call_history_hide', id: entry.id});
          await refreshCallHistory();
        } catch (error) {
          status(error.message);
        } finally {
          open.disabled = false;
        }
      });
      open.className = 'chat-call-history-button';
      open.setAttribute('aria-label', name.textContent + ' · ' + meta.textContent + ' · Kaydı sil');
      const remove = document.createElement('span');
      remove.className = 'chat-call-history-remove';
      remove.textContent = 'Sil';
      open.append(detail, remove);
      row.append(open);
      return row;
    }) : [emptyList('Henüz arama kaydı yok.')]));
  }

  submit(profileForm, async () => {
    const newProfile = !profile;
    await api(null, {action: 'profile', ...Object.fromEntries(new FormData(profileForm))});
    await updateProfile();
    if (newProfile) setView('private-list');
    status('Sohbet profili kaydedildi.');
  });
  submit(photoForm, async () => savePhoto(await scaledImage(photoForm.elements.photo.files[0])));
  get('photo-remove').addEventListener('click', () => savePhoto('').catch(error => status(error.message)));
  submit(searchForm, () => refreshPeople());
  const extensions = {pdf: 'application/pdf', txt: 'text/plain', jpg: 'image/jpeg', jpeg: 'image/jpeg',
    png: 'image/png', webp: 'image/webp', mp3: 'audio/mpeg', wav: 'audio/wav',
    ogg: 'audio/ogg', webm: 'audio/webm', m4a: 'audio/mp4'};
  const mimeFor = file => extensions[file.name.split('.').at(-1).toLowerCase()] || file.type.split(';')[0];

  function showLink(open) {
    get('link-panel').hidden = !open;
    linkToggle.setAttribute('aria-expanded', String(open));
  }

  linkToggle.addEventListener('click', () => {
    showLink(true);
    linkField.focus();
  });
  get('link-clear').addEventListener('click', () => {
    linkField.value = '';
    showLink(false);
  });
  get('attach').addEventListener('click', () => sendForm.elements.file.click());
  const gallery = sendForm.elements.gallery;
  get('gallery').addEventListener('click', () => gallery.click());

  gallery.addEventListener('change', async () => {
    const file = gallery.files[0];
    gallery.value = '';
    if (!file) return;
    const epoch = generation;
    preparingPhoto = true;
    updateComposer();
    status('Fotoğraf hazırlanıyor…');
    try {
      if ((file.type && !file.type.startsWith('image/')) || file.size > 25 * 1024 * 1024) {
        throw new Error('Galeriden 25 MB veya daha küçük bir fotoğraf seç.');
      }
      const canvas = await photoCanvas(file, 1800, '#ffffff');
      const photo = await new Promise(resolve => canvas.toBlob(resolve, 'image/jpeg', .89));
      if (!photo || !photo.size || photo.size > maxBytes) throw new Error('Fotoğraf hazırlanamadı.');
      if (epoch !== generation) return;
      chooseFile(new File([photo], 'Fotoğraf.jpg', {type: 'image/jpeg'}));
      status();
    } catch {
      if (epoch === generation) status('Fotoğraf açılamadı. Galeriden farklı bir fotoğraf seç.');
    } finally {
      preparingPhoto = false;
      updateComposer();
    }
  });

  function chooseFile(file, reviewed = false) {
    selected = file;
    sendForm.elements.file.value = '';
    sendForm.elements.review.checked = reviewed;
    const mustReview = !!file && mimeFor(file) !== 'text/plain';
    get('review').hidden = !mustReview;
    get('file-panel').hidden = !file;
    get('selection').textContent = file?.name || '';
    if (previewUrl) {
      recordPreview.pause();
      recordPreview.removeAttribute('src');
      recordPreview.load();
      imagePreview.removeAttribute('src');
      URL.revokeObjectURL(previewUrl);
      previewUrl = null;
    }
    const kind = file ? mimeFor(file).split('/')[0] : '';
    if (kind === 'audio' || kind === 'image') {
      previewUrl = URL.createObjectURL(file);
      (kind === 'audio' ? recordPreview : imagePreview).src = previewUrl;
    }
    recordPreview.hidden = kind !== 'audio';
    imagePreview.hidden = kind !== 'image';
  }

  sendForm.elements.file.addEventListener('change', () => {
    const file = sendForm.elements.file.files[0];
    if (!file) return;
    if (!file.size || file.size > maxBytes || !Object.values(extensions).includes(mimeFor(file))) {
      sendForm.elements.file.value = '';
      status('Desteklenen ve 5 MB veya daha küçük bir dosya seç.');
      return;
    }
    status();
    chooseFile(file);
  });
  get('remove-selection').addEventListener('click', () => chooseFile(null));

  function microphoneIcon(isRecording) {
    const label = isRecording ? 'Kaydı durdur' : 'Ses kaydet';
    recordButton.setAttribute('aria-label', label);
    recordButton.title = label;
    recordButton.toggleAttribute('data-recording', isRecording);
    const [mic, stop] = recordButton.querySelectorAll('svg');
    mic.toggleAttribute('hidden', isRecording);
    stop.toggleAttribute('hidden', !isRecording);
  }

  function stopRecording(discard = false) {
    const active = recording;
    if (!active) return;
    active.discard ||= discard;
    if (active.recorder.state !== 'inactive') active.recorder.stop();
  }

  recordButton.addEventListener('click', async () => {
    if (recording) {
      stopRecording();
      return;
    }
    if (microphonePending) return;
    if (preparingPhoto) return;
    if (voice.usingMicrophone() || generalCall.inCall()) {
      status('Ses kaydı için önce aramayı bitir.');
      return;
    }
    const epoch = generation;
    microphonePending = true;
    updateComposer();
    let stream;
    try {
      if (!window.MediaRecorder || !navigator.mediaDevices?.getUserMedia) {
        throw new Error('Bu cihazda kayıt açılamadı. Ataç simgesinden hazır bir ses dosyası seçebilirsin.');
      }
      const option = ['audio/webm;codecs=opus', 'audio/mp4', 'audio/ogg;codecs=opus', 'audio/webm']
        .find(type => MediaRecorder.isTypeSupported?.(type));
      stream = await window.optiprofilOpenMicrophone();
      if (epoch !== generation || document.hidden) {
        stream.getTracks().forEach(track => track.stop());
        return;
      }
      let recorder;
      try { recorder = new MediaRecorder(stream, option ? {mimeType: option} : undefined); }
      catch { recorder = new MediaRecorder(stream); }
      const chunks = [];
      const active = {recorder, discard: false, started: Date.now()};
      recording = active;
      recorder.ondataavailable = event => { if (event.data.size) chunks.push(event.data); };
      recorder.onerror = () => {
        active.discard = true;
        status('Ses kaydı tamamlanamadı.');
        stopRecording(true);
      };
      recorder.onstop = () => {
        clearTimeout(active.timer);
        stream.getTracks().forEach(track => track.stop());
        recording = null;
        microphoneIcon(false);
        if (!active.discard && epoch === generation) {
          const mime = (chunks[0]?.type || recorder.mimeType || option || '').split(';')[0].toLowerCase();
          const extension = { 'audio/mp4': 'm4a', 'audio/webm': 'webm', 'video/webm': 'webm', 'video/mp4': 'm4a',
            'audio/ogg': 'ogg', 'audio/wav': 'wav' }[mime];
          if (chunks.length && extension) {
            const file = new File(chunks, 'Ses kaydı.' + extension, {type: extensions[extension]});
            if (file.size <= maxBytes) {
              chooseFile(file);
              status('Ses kaydı hazır. Önizlemeyi dinleyip denetimi onayladıktan sonra gönderebilirsin.');
            } else status('Ses kaydı 5 MB sınırını aşıyor.');
          } else status('Ses kaydı okunamadı. Tekrar kaydetmeyi dene.');
        }
        updateComposer();
      };
      recorder.start();
      active.timer = setTimeout(() => stopRecording(), 59000);
      microphoneIcon(true);
      status();
    } catch (error) {
      stream?.getTracks().forEach(track => track.stop());
      recording = null;
      microphoneIcon(false);
      status(window.optiprofilMicrophoneError(error));
    } finally {
      microphonePending = false;
      updateComposer();
    }
  });
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) stopRecording();
  });
  window.addEventListener('pagehide', () => stopRecording(true));

  async function encodeStatusMedia(file) {
    if (['image/jpeg', 'image/png', 'image/webp'].includes(file.type) ||
        (!file.type && /\.(jpe?g|png|webp)$/i.test(file.name))) {
      const canvas = await photoCanvas(file, 1600, '#ffffff');
      return {name: 'durum.jpg', mime: 'image/jpeg', data: canvas.toDataURL('image/jpeg', .87).split(',')[1]};
    }
    if (file.size > maxBytes) throw new Error('Durum videosu en fazla 5 MB olabilir.');
    const data = await encodeFile(file);
    const formats = {mov: 'video/quicktime', mp4: 'video/mp4', webm: 'video/webm'};
    data.mime = formats[file.name.split('.').at(-1).toLowerCase()] || data.mime;
    if (!Object.values(formats).includes(data.mime)) throw new Error('MP4, MOV veya WebM videosu seç.');
    return data;
  }

  function encodeFile(file) {
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => resolve({name: file.name, mime: mimeFor(file), data: reader.result.split(',')[1]});
      reader.onerror = () => reject(new Error('Dosya okunamadı.'));
      reader.readAsDataURL(file);
    });
  }

  sendForm.addEventListener('submit', async event => {
    event.preventDefault();
    if (sending || recording || microphonePending || preparingPhoto) return;
    const form = sendForm.elements;
    const draft = {message: form.message.value, link: form.link.value.trim(), file: selected,
      review: form.review.checked, reply: replyTo,
      mentions: [...selectedMentions].filter(([, name]) => form.message.value.includes('@' + name)).map(([id]) => id)};
    if (!draft.message.trim() && !draft.link && !draft.file) {
      status('Mesaj yaz, bağlantı ekle veya bir dosya seç.');
      return;
    }
    if (draft.file && mimeFor(draft.file) !== 'text/plain' && !draft.review) {
      status('Göndermek için ekin altındaki içerik denetimi kutusunu işaretle.');
      form.review.focus();
      return;
    }
    const typed = draft.message.trim();
    const standalone = /^(?:https:\/\/|www\.|(?:[a-z0-9-]+\.)+[a-z]{2,}(?:[\/?#]|$))\S*$/i.test(typed);
    const link = draft.link || (standalone ? typed : '');
    const target = link && parseLink(link);
    if (link && !target) {
      status('Geçerli bir HTTPS bağlantısı gir.');
      if (draft.link) linkField.focus();
      return;
    }
    const message = !draft.link && standalone ? '' : draft.message;
    const room = peer?.id ?? null;
    const epoch = generation;
    sending = true;
    updateComposer();
    status(draft.file ? 'Ek denetleniyor…' : '');
    try {
      const attachment = draft.file ? await encodeFile(draft.file) : undefined;
      await api(null, {action: 'send', message, link: target?.href || '',
        attachment, review: draft.review, peer: room, reply_to: draft.reply?.id ?? null, mentions: draft.mentions});
      if (epoch === generation && form.message.value === draft.message && form.link.value.trim() === draft.link
          && selected === draft.file && replyTo === draft.reply) {
        form.message.value = '';
        form.link.value = '';
        showLink(false);
        chooseFile(null);
        selectedMentions.clear();
        pickReply(null);
        status();
      }
      const cached = drafts.get(room ?? '');
      if (cached?.message === draft.message && cached.link === draft.link && cached.file === draft.file) {
        drafts.delete(room ?? '');
      }
      if (epoch !== generation) status();
      if (epoch === generation) await refreshThread();
    } catch (error) {
      if (epoch === generation) status(error.message);
    } finally {
      sending = false;
      updateComposer();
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

  const voice = window.optiprofilVoice(api, status, contact => setView('private', contact),
    () => !recording && !microphonePending, () => generalCall.inCall());
  const generalCall = window.optiprofilGeneralCall(api, status,
    () => !recording && !microphonePending && !voice.inCall(), () => peer?.group ? peer.id : null);

  const muteControls = ['messages', 'calls'].map(kind => [kind, get('mute-' + kind)]);
  const mutePanel = get('mute-settings');
  let mutePending = false;

  async function editMutes(kind, checked) {
    const scope = peer?.group ? 'group' : 'private';
    mutePending = true;
    muteControls.forEach(([, control]) => { control.disabled = true; });
    try {
      const result = kind
        ? await api(null, {action: 'notification_mute', scope, kind, muted: checked})
        : await api({view: 'notification_mutes'});
      if (!mutePanel.hidden) {
        const activeScope = peer?.group ? 'group' : 'private';
        for (const [category, control] of muteControls) {
          control.checked = !!result.mutes[activeScope + '_' + category];
        }
      }
    } catch (error) {
      if (kind) get('mute-' + kind).checked = !checked;
      else {
        mutePanel.hidden = true;
        get('mute-toggle').setAttribute('aria-expanded', 'false');
      }
      status(error.message);
    } finally {
      mutePending = false;
      muteControls.forEach(([, control]) => { control.disabled = false; });
    }
  }

  get('mute-toggle').addEventListener('click', () => {
    if (mutePending) return;
    mutePanel.hidden = !mutePanel.hidden;
    get('mute-toggle').setAttribute('aria-expanded', String(!mutePanel.hidden));
    if (!mutePanel.hidden) {
      get('mute-scope').textContent = peer?.group ? 'Grup bildirimleri' : 'Özel sohbet bildirimleri';
      editMutes();
    }
  });
  for (const [kind, control] of muteControls) {
    control.addEventListener('change', () => editMutes(kind, control.checked));
  }
  get('video-call').addEventListener('click', () => {
    if (recording || microphonePending) return status('Arama için önce ses kaydını durdur.');
    (peer?.group ? generalCall.join(true) : voice.start(peer, true)).catch(error => status(error.message));
  });
  get('voice-call').addEventListener('click', () => {
    if (recording || microphonePending) status('Arama için önce ses kaydını durdur.');
    else if (peer?.group) generalCall.join(false).catch(error => status(error.message));
    else (peer?.id === profile?.id ? voice.test() : voice.start(peer)).catch(error => status(error.message));
  });
  get('room-profile').addEventListener('click', () => previewProfile(peer).catch(error => status(error.message)));
  get('reply-clear').addEventListener('click', () => pickReply(null));
  get('mention-toggle').addEventListener('click', () => {
    const open = get('mentions').hidden;
    showMentions(open).catch(error => status(error.message));
    if (open) mentionQuery.focus();
  });
  mentionQuery.addEventListener('input', () => showMentions(true).catch(error => status(error.message)));
  sendForm.elements.message.addEventListener('keyup', event => {
    if (event.key === '@') showMentions(true).catch(error => status(error.message));
  });
  get('search-toggle').addEventListener('click', () => {
    messageSearch.hidden = !messageSearch.hidden;
    get('search-toggle').setAttribute('aria-expanded', String(!messageSearch.hidden));
    if (!messageSearch.hidden) messageSearch.elements.q.focus();
    else if (messageQuery) {
      messageSearch.reset();
      runMessageSearch('');
    }
  });
  function runMessageSearch(value) {
    messageQuery = value.trim();
    generation++;
    history = new Map();
    messages.replaceChildren();
    older = false;
    get('older').hidden = true;
    refreshThread().catch(error => status(error.message));
  }
  messageSearch.addEventListener('submit', event => { event.preventDefault(); runMessageSearch(messageSearch.elements.q.value); });
  get('search-clear').addEventListener('click', () => { messageSearch.reset(); runMessageSearch(''); });
  let presencePending = false;

  async function refreshPresence() {
    if (document.hidden || presencePending) return;
    presencePending = true;
    try {
      const response = await fetch('/session/android', {
        headers: {'X-ProfilX-Presence': '1'}, cache: 'no-store',
      });
      const count = response.headers.get('X-ProfilX-Active-Count');
      get('online').textContent = response.ok && count !== null && /^\d+$/.test(count)
        ? count + ' çevrimiçi' : 'Çevrimiçi sayısı alınamadı';
    } catch {
      get('online').textContent = 'Çevrimiçi sayısı alınamadı';
    } finally {
      presencePending = false;
    }
  }

  let noticeSnapshot = '';
  let noticePending = false;
  let noticeRead = 0;
  const noticeClear = get('notice-clear');
  async function refreshNotices(force = false) {
    if (noticePending && !force) return;
    noticePending = true;
    const request = ++noticeRead;
    const epoch = generation;
    let entries;
    try {
      ({entries} = await api({view: 'notices', recent: '1', since: Date.now() - 24 * 60 * 60 * 1000}));
    } finally {
      if (request === noticeRead) noticePending = false;
    }
    if (epoch !== generation || request !== noticeRead) return;
    const snapshot = JSON.stringify(entries);
    if (noticeSnapshot === snapshot) return;
    noticeSnapshot = snapshot;
    const list = get('notice-list');
    noticeClear.hidden = !entries.length;
    list.replaceChildren();
    if (!entries.length) {
      const empty = document.createElement('li');
      empty.textContent = 'Yeni sohbet bildirimi yok.';
      list.append(empty);
    }
    for (const entry of entries) {
      const item = document.createElement('li');
      const label = entry.kind === 'mention' ? 'Senden bahsetti'
        : entry.kind === 'general_call' ? 'Grup araması'
        : entry.kind === 'call' ? (entry.ringing ? 'Gelen arama' : 'Arama')
        : ({reply: 'Mesajını yanıtladı', friend_request: 'Arkadaşlık isteği gönderdi',
          friend_accepted: 'Arkadaşlık isteğini kabul etti', company_owner: 'Firma Sahibi rozeti verdi'}[entry.kind]
          || {audio: 'Ses kaydı gönderdi', image: 'Fotoğraf gönderdi', document: 'Belge gönderdi',
            link: 'Bağlantı gönderdi'}[entry.content_kind]
          || 'Yeni mesaj');
      const notification = entry.preview ? 'ProfilX · ' + entry.first_name + ' · ' + entry.preview
        : entry.company + ' · ' + entry.first_name + ' · ' + label;
      item.append(button(notification, async () => {
        if (entry.ringing && entry.call_id) voice.openCall(entry.call_id);
        if (entry.target === 'people') setView('people');
        else await noticeRoom(entry.peer);
      }, true));
      const time = document.createElement('time');
      time.textContent = clock.format(new Date(entry.created));
      time.dateTime = new Date(entry.created).toISOString();
      item.append(time);
      const remove = button('Sil', async () => {
        await api(null, {action: 'dismiss_notice', id: entry.id});
        await refreshNotices(true);
      }, true);
      remove.setAttribute('aria-label', entry.first_name + ' · ' + label + ' bildirimini sil');
      item.append(remove);
      list.append(item);
    }
  }

  noticeClear.addEventListener('click', async () => {
    if (!confirm('Tüm sohbet bildirimleri geçmişinden silinsin mi?')) return;
    noticeClear.disabled = true;
    try {
      await api(null, {action: 'clear_notices'});
      await refreshNotices(true);
    } catch (error) {
      status(error.message);
    } finally {
      noticeClear.disabled = false;
    }
  });

  refreshPresence();
  function refreshActivity() {
    if (document.hidden || initialError || !profile) return;
    refreshFriendBadge().catch(() => {});
    if (view === 'notices') refreshNotices().catch(error => status(error.message));
  }

  document.addEventListener('visibilitychange', () => {
    refreshPresence();
    refreshActivity();
    if (!document.hidden && profile) refreshStatuses().catch(() => {});
  });
  setInterval(refreshPresence, 20000);
  setInterval(() => {
    if (document.hidden || !profile) return;
    if (!get('own-status').contains(document.activeElement)) {
      refreshStatuses().catch(error => status(error.message));
    }
    if (view === 'call-history') refreshCallHistory().catch(error => status(error.message));
  }, 30000);
  setInterval(refreshActivity, 1500);

  async function noticeRoom(contact) {
    if (!profile) return setView('profile');
    if (contact?.startsWith('group:')) {
      const {group} = await api({view: 'group', peer: contact});
      return setView('private', group);
    }
    if (contact) {
      const details = (await api({view: 'public_profile', peer: contact})).profile;
      if (details.id === profile.id || (details.chat_available && (details.can_message || details.can_read))) return setView('private', details);
    }
    setView('private-list');
  }
  function openNotification({peer: contact, call, target, answer}) {
    if (target === 'people' && profile) return setView('people');
    if (call) {
      stopRecording(true);
      voice.openCall(call, answer === true);
      if (!contact) return;
    }
    noticeRoom(contact).catch(error => status(error.message));
  }
  window.addEventListener('optiprofil-chat-notice', event => {
    delete window.profilxPendingNotice;
    openNotification(event.detail);
  });
  window.profilxChatNotice = openNotification;
  updateProfile().then(() => {
    refreshFriendBadge().catch(() => {});
    const query = new URLSearchParams(location.search);
    const initialView = query.get('view');
    if (profile) refreshStatuses().catch(() => {});
    if (window.profilxPendingNotice) {
      const notice = window.profilxPendingNotice;
      delete window.profilxPendingNotice;
      return openNotification(notice);
    }
    if (profile && ['people', 'notices', 'private-list', 'statuses', 'call-history', 'settings'].includes(initialView)) setView(initialView);
    else return noticeRoom(query.get('peer'));
  }).catch(error => {
    initialError = true;
    status(error.message);
  });
  setInterval(updateComposer, 250);
  setInterval(() => {
    if (document.hidden || initialError || !profile) return;
    if (view === 'private-list') refreshPrivateContacts().catch(error => status(error.message));
    if (view === 'people' && !morePending) refreshPeople().catch(error => status(error.message));
    if (!loadingOlder && view === 'private') refreshThread().catch(error => status(error.message));
  }, 3500);
})();
