'use strict';

const optiprofilCallAudioConstraints = {
  echoCancellation: {ideal: true},
  noiseSuppression: {ideal: true},
  autoGainControl: {ideal: true},
  channelCount: {ideal: 1}
};

window.optiprofilOpenMicrophone = async function openMicrophone(audio = true) {
  const devices = navigator.mediaDevices;
  if (!devices?.getUserMedia) throw new Error('Bu cihazda mikrofon açılamıyor.');
  try {
    return await devices.getUserMedia({audio});
  } catch (error) {
    if (error.name !== 'NotReadableError' && error.name !== 'AbortError') throw error;
    // Retry without communication-mode processing if the default route could not start.
    return devices.getUserMedia({audio: {echoCancellation: false, noiseSuppression: false, autoGainControl: false}});
  }
};

window.optiprofilMicrophoneError = function microphoneError(error) {
  switch (error.name) {
    case 'NotAllowedError':
      return 'OptiProfil için mikrofon izni verip tekrar dene.';
    case 'NotFoundError':
      return 'Kullanılabilir mikrofon bulunamadı.';
    case 'NotReadableError':
    case 'AbortError':
      return 'Mikrofon başlatılamadı. Android’de mikrofon erişiminin açık olduğunu kontrol edip tekrar dene.';
    default:
      return error.message;
  }
};

function cameraConstraints(selection) {
  return {
    ...selection,
    width: {ideal: 960, max: 1280},
    height: {ideal: 540, max: 720},
    frameRate: {ideal: 24, max: 24}
  };
}

function captureMedia(video) {
  if (!video) return window.optiprofilOpenMicrophone(optiprofilCallAudioConstraints);
  if (!navigator.mediaDevices?.getUserMedia) {
    return Promise.reject(new Error('Bu cihazda kamera açılamıyor.'));
  }
  return navigator.mediaDevices.getUserMedia({
    audio: optiprofilCallAudioConstraints,
    video: cameraConstraints({facingMode: {ideal: 'user'}})
  });
}

async function tuneSender(sender, kind, group = false) {
  try {
    const parameters = sender.getParameters();
    const encoding = parameters.encodings?.[0];
    if (!encoding) return;
    if (kind === 'video') {
      encoding.maxBitrate = group ? 550_000 : 1_200_000;
      encoding.maxFramerate = 24;
      parameters.degradationPreference = 'balanced';
    } else {
      encoding.maxBitrate = 64_000;
      encoding.priority = 'high';
      encoding.networkPriority = 'high';
    }
    await sender.setParameters(parameters);
  } catch {
    // Older WebViews can continue with the browser's default encoding.
  }
}

function mediaError(error, video) {
  if (!video) return window.optiprofilMicrophoneError(error);
  switch (error.name) {
    case 'NotAllowedError': return 'Kamera ve mikrofon izni verip tekrar dene.';
    case 'NotFoundError': return 'Kullanılabilir kamera veya mikrofon bulunamadı.';
    case 'NotReadableError':
    case 'AbortError': return 'Kamera veya mikrofon başlatılamadı.';
    default: return error.message;
  }
}

function candidateKey(candidate) {
  return JSON.stringify([candidate.candidate, candidate.sdpMid, candidate.sdpMLineIndex]);
}

function callMicrophoneToggle(control, getStream) {
  const sync = () => {
    const tracks = getStream()?.getAudioTracks() || [];
    const muted = tracks.length > 0 && tracks.every(track => !track.enabled);
    control.hidden = tracks.length === 0;
    control.setAttribute('aria-pressed', String(muted));
    control.textContent = muted ? 'Sesimi aç' : 'Sesimi kapat';
  };
  control.addEventListener('click', () => {
    const tracks = getStream()?.getAudioTracks() || [];
    const enable = tracks.every(track => !track.enabled);
    for (const track of tracks) track.enabled = enable;
    sync();
  });
  return sync;
}

window.optiprofilVoice = function optiprofilVoice(api, announce, showPeer, microphoneFree, groupBusy) {
  const box = document.getElementById('chat-call-box');
  const label = document.getElementById('chat-call-status');
  const peerLabel = document.getElementById('chat-call-peer');
  const accept = document.getElementById('chat-call-accept');
  const end = document.getElementById('chat-call-end');
  const audio = document.getElementById('chat-call-audio');
  const videos = document.getElementById('chat-call-videos');
  const localVideo = document.getElementById('chat-call-local');
  const remoteVideo = document.getElementById('chat-call-remote');
  const camera = document.getElementById('chat-call-camera');
  const flipCamera = document.createElement('button');
  flipCamera.type = 'button';
  flipCamera.hidden = true;
  camera.after(flipCamera);
  let current = null;
  let facingMode = 'user';
  let rtc = null;
  let microphone = null;
  const syncMicrophone = callMicrophoneToggle(document.getElementById('chat-call-mute'), () => microphone);
  let incomingIce = null;
  let busy = false;
  let polling = false;
  let interval = 0;
  let lastIdlePoll = 0;
  let lastPing = 0;
  const query = new URLSearchParams(location.search);
  let pendingId = query.get('call') || '';
  let answerRequested = query.get('answer') === '1' ? pendingId : '';
  let localCandidates = [];
  let sentCandidates = new Set();
  let remoteCandidates = new Set();
  let flushing = false;
  let offerReady = false;
  let leaving = false;
  let connectionTimer = 0;
  let iceServers = [];
  let managedTurn = false;

  function show(phase, text, name = current?.name) {
    const inbound = phase === 'incoming';
    box.dataset.phase = phase;
    peerLabel.textContent = name || '';
    peerLabel.hidden = !name;
    label.textContent = text;
    accept.hidden = !inbound;
    accept.textContent = current?.video ? 'Görüntülü kabul et' : 'Kabul et';
    accept.disabled = inbound && !current?.offer;
    end.textContent = inbound ? 'Reddet' : 'Aramayı bitir';
    box.hidden = false;
  }

  function setAppMusicPaused(paused) {
    window.OptiProfilCallAudio?.setActive(paused);
  }

  function clear(text = '') {
    setAppMusicPaused(false);
    if (rtc) rtc.close();
    rtc = null;
    localCandidates = [];
    sentCandidates = new Set();
    remoteCandidates = new Set();
    flushing = false;
    offerReady = false;
    answerRequested = '';
    clearTimeout(connectionTimer);
    microphone?.getTracks().forEach(track => track.stop());
    microphone = null;
    syncMicrophone();
    incomingIce = null;
    audio.srcObject = null;
    audio.controls = false;
    localVideo.srcObject = null;
    remoteVideo.srcObject = null;
    videos.hidden = true;
    camera.hidden = true;
    camera.disabled = false;
    flipCamera.hidden = true;
    flipCamera.disabled = false;
    facingMode = 'user';
    camera.textContent = 'Kamerayı kapat';
    audio.volume = 1;
    current = null;
    lastPing = 0;
    box.hidden = true;
    if (text) announce(text);
  }

  async function newPeer(ice, video, captured = null) {
    if (!navigator.mediaDevices?.getUserMedia || !window.RTCPeerConnection) {
      throw new Error('Bu cihazda arama kullanılamıyor.');
    }
    setAppMusicPaused(true);
    const [stream, servers] = await Promise.all([captured || captureMedia(video), ice]);
    if (leaving) {
      stream.getTracks().forEach(track => track.stop());
      throw new Error('Arama sona erdi.');
    }
    microphone = stream;
    syncMicrophone();
    if (video) {
      localVideo.hidden = false;
      localVideo.srcObject = stream;
      videos.hidden = false;
      camera.hidden = false;
    }
    rtc = new RTCPeerConnection({iceServers: servers || []});
    rtc.onicecandidate = event => {
      if (!event.candidate) return;
      const candidate = event.candidate.toJSON();
      const key = candidateKey(candidate);
      if (sentCandidates.has(key)) return;
      sentCandidates.add(key);
      localCandidates.push(candidate);
      flushCandidates();
    };
    for (const track of [...stream.getAudioTracks(), ...stream.getVideoTracks()]) {
      if (track.kind === 'video' && 'contentHint' in track) track.contentHint = 'motion';
      rtc.addTrack(track, stream);
    }
    if (video) {
      facingMode = stream.getVideoTracks()[0]?.getSettings().facingMode || 'user';
      updateFlipCamera();
      flipCamera.hidden = false;
    }
    rtc.ontrack = event => {
      if (event.track.kind === 'video') {
        remoteVideo.srcObject = new MediaStream([event.track]);
      } else {
        audio.srcObject = new MediaStream([event.track]);
        audio.play().catch(() => {
          if (audio.srcObject) audio.controls = true;
        });
      }
    };
    rtc.onconnectionstatechange = () => {
      if (rtc?.connectionState === 'connected') {
        clearTimeout(connectionTimer);
        show('connected', video ? 'Görüntülü görüşme' : 'Sesli görüşme');
      }
      if (rtc?.connectionState === 'failed') close('Arama bağlantısı kurulamadı.');
    };
  }

  async function flushCandidates() {
    if (!offerReady || !current?.id || !rtc || flushing || !localCandidates.length) return;
    const id = current.id;
    const connection = rtc;
    const batch = localCandidates.splice(0, 8);
    flushing = true;
    let delivered = false;
    try {
      await api(null, {action: 'call_candidates', id, candidates: batch});
      delivered = true;
    } catch {
      if (rtc === connection) localCandidates.unshift(...batch);
    } finally {
      if (rtc === connection) {
        flushing = false;
        if (delivered) flushCandidates();
      }
    }
  }

  async function receiveCandidates(candidates = []) {
    const connection = rtc;
    if (!connection?.remoteDescription) return;
    for (const candidate of candidates) {
      const key = candidateKey(candidate);
      if (rtc !== connection || remoteCandidates.has(key)) continue;
      remoteCandidates.add(key);
      try { await connection.addIceCandidate(candidate); }
      catch { /* This route is unusable; other candidates can still connect. */ }
    }
  }

  async function localSdp(description) {
    const connection = rtc;
    await connection.setLocalDescription(description);
    for (const sender of connection.getSenders()) void tuneSender(sender, sender.track.kind);
    return connection.localDescription.sdp;
  }

  function watchConnection() {
    clearTimeout(connectionTimer);
    const connection = rtc;
    connectionTimer = setTimeout(() => {
      if (rtc === connection && rtc?.connectionState !== 'connected') {
        close('Arama bağlantısı kurulamadı. İnternet bağlantını kontrol edip tekrar dene.');
      }
    }, 20000);
  }

  function iceForCall(id, fallback, useManaged) {
    if (!useManaged) return fallback;
    return api({view: 'call_ice', call: id}).then(result => result.ice).catch(() => fallback);
  }

  async function start(profile, video = false) {
    if (busy || current || groupBusy()) throw new Error('Bir arama zaten devam ediyor.');
    busy = true;
    show('outgoing', video ? 'Görüntülü aranıyor…' : 'Aranıyor…', profile.first_name);
    end.disabled = true;
    const capture = captureMedia(video).then(stream => ({stream}), error => ({error}));
    try {
      const result = await api(null, {action: 'call_start', peer: profile.id});
      current = {id: result.id, name: profile.first_name, status: 'ringing', video};
      const ice = iceForCall(result.id, result.ice ?? iceServers, result.managed_turn);
      if (leaving) {
        await api(null, {action: 'call_end', id: result.id}).catch(() => {});
        throw new Error('Arama sona erdi.');
      }
      const {stream, error} = await capture;
      if (error) throw error;
      await newPeer(ice, video, stream);
      const offer = await localSdp(await rtc.createOffer());
      await api(null, {action: 'call_offer', id: result.id, offer});
      offerReady = true;
      flushCandidates();
    } catch (error) {
      if (current?.id && !current.incoming) {
        await api(null, {action: 'call_end', id: current.id}).catch(() => {});
      }
      capture.then(({stream}) => stream?.getTracks().forEach(track => track.stop()));
      clear(mediaError(error, video));
    } finally {
      end.disabled = false;
      busy = false;
    }
  }

  async function test() {
    if (busy || current || groupBusy() || !microphoneFree()) throw new Error('Önce mevcut aramayı veya kaydı bitir.');
    if (!navigator.mediaDevices?.getUserMedia) throw new Error('Bu cihazda mikrofon açılamadı.');
    busy = true;
    end.disabled = true;
    show('connecting', 'Mikrofon açılıyor…');
    try {
      setAppMusicPaused(true);
      microphone = await window.optiprofilOpenMicrophone();
      syncMicrophone();
      current = {local: true};
      audio.volume = .35;
      audio.srcObject = microphone;
      await audio.play();
      show('connected', 'Mikrofondan gelen sesi kulaklıkla dinleyebilirsin.', 'Kendi araman');
    } catch (error) {
      clear(window.optiprofilMicrophoneError(error));
    } finally {
      end.disabled = false;
      busy = false;
    }
  }

  async function answer() {
    if (!current?.incoming || busy || !current.offer) return;
    if (!microphoneFree()) {
      announce('Aramayı cevaplamadan önce ses kaydını durdur.');
      return;
    }
    busy = true;
    answerRequested = '';
    const incoming = current;
    offerReady = true;
    end.disabled = true;
    show('connecting', incoming.video ? 'Görüntülü bağlantı kuruluyor…' : 'Sesli bağlantı kuruluyor…');
    try {
      await newPeer(incomingIce ?? iceForCall(incoming.id, iceServers, managedTurn), incoming.video);
      await rtc.setRemoteDescription({type: 'offer', sdp: incoming.offer});
      const answer = await localSdp(await rtc.createAnswer());
      receiveCandidates(incoming.candidates);
      await api(null, {action: 'call_answer', id: incoming.id, answer});
      current = {...incoming, status: 'active'};
      flushCandidates();
      watchConnection();
      showPeer(incoming.profile);
    } catch (error) {
      if (current?.id) await api(null, {action: 'call_end', id: current.id}).catch(() => {});
      clear(mediaError(error, incoming.video));
    } finally {
      end.disabled = false;
      busy = false;
    }
  }

  async function close(message = 'Arama sona erdi.') {
    if (busy) return;
    const id = current?.id;
    clear(message);
    if (id) await api(null, {action: 'call_end', id}).catch(() => {});
  }

  async function poll() {
    if (polling || busy || groupBusy() || current?.local || (document.hidden && !current && !pendingId)) return;
    if (!current && !pendingId) {
      const now = Date.now();
      if (now - lastIdlePoll < 1000) return;
      lastIdlePoll = now;
    }
    polling = true;
    const id = current?.id || pendingId;
    pendingId = '';
    try {
      const result = await api({view: 'calls', ...(id ? {call: id} : {})});
      if (busy || groupBusy() || current?.local) return;
      if (result.ice) iceServers = result.ice;
      managedTurn = result.managed_turn === true;
      const call = result.call;
      if (!call) {
        if (current) clear('Arama sona erdi.');
        return;
      }
      if (['ended', 'finished', 'declined', 'missed'].includes(call.status)) {
        if (current || id) clear(call.status === 'missed' ? 'Arama cevapsız kaldı.' : call.status === 'declined' ?
          'Arama reddedildi.' : 'Arama sona erdi.');
        return;
      }
      const entering = current?.id !== call.id;
      if (entering && call.incoming) incomingIce = iceForCall(call.id, iceServers, managedTurn);
      const offerArrived = !current?.offer && !!call.offer;
      current = call;
      if ((entering || offerArrived) && call.incoming) {
        const kind = call.video ? 'Gelen görüntülü arama' : 'Gelen sesli arama';
        show('incoming', call.offer ? kind : kind + ' · Hazırlanıyor…');
      }
      if (answerRequested === call.id && call.incoming && call.offer && call.status === 'ringing') {
        await answer();
        return;
      }
      if (rtc && !call.incoming && call.status === 'active' && call.answer && !rtc.remoteDescription) {
        show('connecting', call.video ? 'Görüntülü bağlantı kuruluyor…' : 'Sesli bağlantı kuruluyor…');
        await rtc.setRemoteDescription({type: 'answer', sdp: call.answer});
        watchConnection();
      }
      await receiveCandidates(call.candidates);
      flushCandidates();
      if (rtc && call.status === 'active' && Date.now() - lastPing >= 10000) {
        lastPing = Date.now();
        api(null, {action: 'call_ping', id: call.id}).catch(() => {});
      }
    } catch (error) {
      if (!current && id) announce(error.message);
    } finally {
      polling = false;
    }
  }

  function updateFlipCamera() {
    flipCamera.textContent = facingMode === 'environment' ? 'Ön kameraya geç' : 'Arka kameraya geç';
  }

  flipCamera.addEventListener('click', async () => {
    const connection = rtc;
    const stream = microphone;
    const previous = stream?.getVideoTracks()[0];
    const sender = connection?.getSenders().find(item => item.track === previous);
    if (!previous || !sender || flipCamera.disabled) return;

    const target = facingMode === 'environment' ? 'user' : 'environment';
    const previousFacing = facingMode;
    const previousDevice = previous.getSettings().deviceId;
    const enabled = previous.enabled;
    const isCurrent = () => rtc === connection && microphone === stream;

    async function replaceCamera(constraints) {
      const videoStream = await navigator.mediaDevices.getUserMedia({
        video: cameraConstraints(constraints),
        audio: false
      });
      const track = videoStream.getVideoTracks()[0];
      try {
        if (!isCurrent()) return;
        track.enabled = enabled;
        if ('contentHint' in track) track.contentHint = 'motion';
        await sender.replaceTrack(track);
        if (!isCurrent()) return;
        stream.removeTrack(previous);
        stream.addTrack(track);
        localVideo.srcObject = stream;
        localVideo.hidden = !enabled;
      } finally {
        if (!stream.getVideoTracks().includes(track)) {
          videoStream.getTracks().forEach(item => item.stop());
        }
      }
    }

    camera.disabled = true;
    flipCamera.disabled = true;
    // Mobile devices may only allow one active camera at a time.
    previous.stop();
    try {
      await replaceCamera({facingMode: {exact: target}});
      if (isCurrent()) {
        facingMode = target;
        updateFlipCamera();
      }
    } catch {
      if (!isCurrent()) return;
      try {
        await replaceCamera(previousDevice
          ? {deviceId: {exact: previousDevice}}
          : {facingMode: {ideal: previousFacing}});
      } catch {
        if (isCurrent()) localVideo.hidden = true;
      }
      if (isCurrent()) announce(target === 'environment' ? 'Arka kameraya geçilemedi.' : 'Ön kameraya geçilemedi.');
    } finally {
      if (isCurrent()) {
        camera.disabled = false;
        flipCamera.disabled = false;
      }
    }
  });

  camera.addEventListener('click', () => {
    const track = microphone?.getVideoTracks()[0];
    if (!track) return;
    track.enabled = !track.enabled;
    localVideo.hidden = !track.enabled;
    camera.textContent = track.enabled ? 'Kamerayı kapat' : 'Kamerayı aç';
  });
  accept.addEventListener('click', answer);
  end.addEventListener('click', () => close());
  window.addEventListener('pageshow', () => { leaving = false; });
  window.addEventListener('pagehide', () => {
    leaving = true;
    if (current?.id) {
      fetch('/api/chat', {method: 'POST', keepalive: true, headers: {'Content-Type': 'application/json'},
        body: JSON.stringify({action: 'call_end', id: current.id})}).catch(() => {});
    }
    clearInterval(interval);
    clear();
  });
  return {
    start,
    test,
    usingMicrophone() { return !!microphone || busy; },
    inCall() { return !!current || busy; },
    openCall(id, acceptImmediately = false) {
      if (current && current.id !== id) return;
      if (!current) pendingId = id;
      if (acceptImmediately) answerRequested = id;
      poll();
    },
    enable() {
      if (!interval) interval = setInterval(poll, 350);
      poll();
    }
  };
};

window.optiprofilGeneralCall = function optiprofilGeneralCall(api, announce, canJoin, currentGroup) {
  const get = id => document.getElementById('chat-general-' + id);
  const joinButton = get('join');
  const box = get('call-box');
  const label = get('call-status');
  const camera = get('call-camera');
  const streams = get('call-streams');
  const connections = new Map();
  let available = null;
  let availableGroup = null;
  let joined = null;
  let media = null;
  const syncMicrophone = callMicrophoneToggle(get('call-mute'), () => media);
  let busy = false;
  let polling = false;
  let enabled = false;
  let lastPing = 0;
  let leaving = false;

  function render() {
    joinButton.hidden = currentGroup() !== availableGroup || !available || !!joined;
    if (available) {
      joinButton.textContent = (available.video ? 'Görüntülü aramaya katıl' : 'Sesli aramaya katıl') +
        ' · ' + available.count + ' kişi';
    }
    box.hidden = !joined;
    if (joined) {
      const connected = [...connections.values()].filter(peer => peer.rtc.connectionState === 'connected').length;
      box.dataset.phase = connected ? 'connected' : 'connecting';
      label.textContent = (joined.video ? 'Grup görüntülü araması' : 'Grup sesli araması') +
        ' · ' + (joined.count === 1 ? 'Katılımcılar bekleniyor' : (connected + 1) + '/' + joined.count + ' bağlı');
    }
  }

  function removePeer(id) {
    const peer = connections.get(id);
    if (!peer) return;
    connections.delete(id);
    peer.rtc.close();
    for (const element of peer.players.values()) {
      element.srcObject = null;
      element.remove();
    }
  }

  function clear() {
    for (const id of connections.keys()) removePeer(id);
    for (const player of streams.children) player.srcObject = null;
    streams.replaceChildren();
    media?.getTracks().forEach(track => track.stop());
    media = null;
    syncMicrophone();
    joined = null;
    available = null;
    camera.hidden = true;
    camera.textContent = 'Kamerayı kapat';
    lastPing = 0;
    window.OptiProfilCallAudio?.setActive(false);
    render();
  }

  async function syncPeer(call, result) {
    const stream = media;
    let peer = connections.get(call.id);
    if (!peer) {
      if (call.incoming && !call.offer) return;
      const ice = result.managed_turn
        ? await api({view: 'call_ice', call: call.id}).then(value => value.ice).catch(() => result.ice)
        : result.ice;
      if (media !== stream) return;
      const rtc = new RTCPeerConnection({iceServers: ice});
      peer = {rtc, queue: [], received: new Set(), players: new Map(), signaled: false};
      connections.set(call.id, peer);
      rtc.onconnectionstatechange = render;
      rtc.onicecandidate = ({candidate}) => {
        if (candidate) peer.queue.push(candidate.toJSON());
      };
      rtc.ontrack = ({track}) => {
        if (connections.get(call.id) !== peer) return;
        const player = document.createElement(track.kind === 'video' ? 'video' : 'audio');
        player.autoplay = true;
        player.playsInline = true;
        player.muted = track.kind === 'video';
        player.setAttribute('aria-label', call.name + (track.kind === 'video' ? ' · Görüntü' : ' · Ses'));
        player.srcObject = new MediaStream([track]);
        streams.append(player);
        peer.players.set(track.kind, player);
        player.play().catch(() => {
          if (track.kind === 'audio') player.controls = true;
        });
      };
      for (const track of [...stream.getAudioTracks(), ...stream.getVideoTracks()]) rtc.addTrack(track, stream);
    }
    const {rtc} = peer;
    if (!peer.signaled) {
      const type = call.incoming ? 'answer' : 'offer';
      if (!rtc.localDescription) {
        if (call.incoming && !rtc.remoteDescription) {
          await rtc.setRemoteDescription({type: 'offer', sdp: call.offer});
        }
        await rtc.setLocalDescription(call.incoming ? await rtc.createAnswer() : await rtc.createOffer());
        await Promise.all(rtc.getSenders().map(sender => tuneSender(sender, sender.track.kind, true)));
      }
      if (media !== stream) return;
      peer.description ??= rtc.localDescription.sdp;
      await api(null, {action: 'call_' + type, id: call.id, [type]: peer.description});
      peer.signaled = true;
    }
    if (call.answer && !rtc.remoteDescription) {
      await rtc.setRemoteDescription({type: 'answer', sdp: call.answer});
    }
    if (rtc.remoteDescription) {
      for (const candidate of call.candidates) {
        const key = candidateKey(candidate);
        if (peer.received.has(key)) continue;
        peer.received.add(key);
        await rtc.addIceCandidate(candidate).catch(() => {});
      }
    }
    while (media === stream && peer.queue.length) {
      const candidates = peer.queue.slice(0, 8);
      await api(null, {action: 'call_candidates', id: call.id, candidates});
      peer.queue.splice(0, candidates.length);
    }
  }

  async function poll() {
    if (!enabled || polling || busy || leaving || (!joined && (document.hidden || !currentGroup()))) return;
    polling = true;
    try {
      const active = joined;
      const group = active?.group ?? currentGroup();
      const ping = active && Date.now() - lastPing >= 8000;
      const result = ping ? await api(null, {action: 'general_call_ping', room: active.id, peer: group})
        : await api({view: 'general_call', peer: group});
      if (busy || leaving || joined !== active || (!active && currentGroup() !== group)) return;
      if (ping) lastPing = Date.now();
      if (active && (!result.room?.joined || result.room.id !== active.id)) {
        clear();
        announce('Grup araması sona erdi.');
      }
      available = result.room;
      availableGroup = group;
      if (joined) {
        joined.count = available.count;
        const calls = available.calls.filter(call => ['ringing', 'active'].includes(call.status));
        const present = new Set(calls.map(call => call.id));
        for (const id of connections.keys()) {
          if (!present.has(id)) removePeer(id);
        }
        await Promise.allSettled(calls.map(call => syncPeer(call, result)));
      }
      render();
    } catch (error) {
      if (joined && error.status === 404) {
        clear();
        announce('Grup araması sona erdi.');
      }
    } finally {
      polling = false;
    }
  }

  async function join(video) {
    if (busy || joined) return;
    if (!canJoin()) throw new Error('Grup araması için önce mevcut aramayı veya kaydı bitir.');
    if (!window.RTCPeerConnection) throw new Error('Bu cihazda arama kullanılamıyor.');
    busy = true;
    const group = currentGroup();
    if (!group) { busy = false; return; }
    const room = group === availableGroup ? available : null;
    const withVideo = room?.video ?? video;
    let stream;
    let roomId;
    try {
      window.OptiProfilCallAudio?.setActive(true);
      stream = await captureMedia(withVideo);
      if (leaving || group !== currentGroup()) return;
      const result = await api(null, {action: 'general_call_join', room: room?.id, video: withVideo, peer: group});
      roomId = result.room.id;
      if (leaving) return;
      if (withVideo !== result.room.video) throw new Error('Arama türü değişti. Grup aramasına tekrar katıl.');
      media = stream;
      syncMicrophone();
      joined = {...result.room, group};
      available = result.room;
      availableGroup = group;
      lastPing = Date.now();
      if (withVideo) {
        const local = document.createElement('video');
        local.autoplay = local.playsInline = local.muted = true;
        local.setAttribute('aria-label', 'Kendi görüntün');
        local.srcObject = stream;
        streams.append(local);
        camera.hidden = false;
      }
      render();
    } catch (error) {
      announce(mediaError(error, withVideo));
    } finally {
      if (!joined) {
        stream?.getTracks().forEach(track => track.stop());
        if (roomId) api(null, {action: 'general_call_leave', room: roomId, peer: group}).catch(() => {});
        window.OptiProfilCallAudio?.setActive(false);
      }
      busy = false;
      poll();
    }
  }

  get('call-end').addEventListener('click', async () => {
    if (!joined) return;
    const {id: room, group} = joined;
    busy = true;
    clear();
    try {
      await api(null, {action: 'general_call_leave', room, peer: group});
    } catch (error) {
      announce(error.message);
    } finally {
      busy = false;
      poll();
    }
  });
  camera.addEventListener('click', () => {
    const track = media?.getVideoTracks()[0];
    if (!track) return;
    track.enabled = !track.enabled;
    camera.textContent = track.enabled ? 'Kamerayı kapat' : 'Kamerayı aç';
  });
  joinButton.addEventListener('click', () => join(available?.video ?? false).catch(error => announce(error.message)));
  window.addEventListener('pageshow', () => { leaving = false; poll(); });
  window.addEventListener('pagehide', () => {
    leaving = true;
    if (!joined) return;
    fetch('/api/chat', {method: 'POST', keepalive: true, headers: {'Content-Type': 'application/json'},
      body: JSON.stringify({action: 'general_call_leave', room: joined.id, peer: joined.group})}).catch(() => {});
    clear();
  });
  return {
    enable() {
      if (enabled) return;
      enabled = true;
      setInterval(poll, 1000);
      poll();
    },
    join,
    inCall() { return busy || !!joined; },
    refresh() { render(); poll(); }
  };
};
