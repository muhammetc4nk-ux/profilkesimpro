'use strict';

window.optiprofilOpenMicrophone = async function openMicrophone() {
  const devices = navigator.mediaDevices;
  if (!devices?.getUserMedia) throw new Error('Bu cihazda mikrofon açılamıyor.');
  try {
    return await devices.getUserMedia({audio: true});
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

window.optiprofilVoice = function optiprofilVoice(api, announce, showPeer, microphoneFree) {
  const box = document.getElementById('chat-call-box');
  const label = document.getElementById('chat-call-status');
  const accept = document.getElementById('chat-call-accept');
  const end = document.getElementById('chat-call-end');
  const audio = document.getElementById('chat-call-audio');
  let current = null;
  let rtc = null;
  let microphone = null;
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
  let connectionTimer = 0;
  let iceServers = [];
  let managedTurn = false;

  function show(text, inbound = false) {
    label.textContent = text;
    accept.hidden = !inbound;
    accept.disabled = inbound && !current?.offer;
    end.textContent = inbound ? 'Reddet' : 'Kapat';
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
    answerRequested = '';
    clearTimeout(connectionTimer);
    microphone?.getTracks().forEach(track => track.stop());
    microphone = null;
    audio.srcObject = null;
    audio.volume = 1;
    current = null;
    lastPing = 0;
    box.hidden = true;
    if (text) announce(text);
  }

  async function newPeer(ice, captured = null) {
    if (!navigator.mediaDevices?.getUserMedia || !window.RTCPeerConnection) {
      throw new Error('Bu cihazda sesli arama kullanılamıyor.');
    }
    setAppMusicPaused(true);
    const [stream, servers] = await Promise.all([captured || window.optiprofilOpenMicrophone(), ice]);
    microphone = stream;
    rtc = new RTCPeerConnection({iceServers: servers || []});
    rtc.onicecandidate = event => {
      if (!event.candidate) return;
      const candidate = event.candidate.toJSON();
      if (sentCandidates.has(candidate.candidate)) return;
      sentCandidates.add(candidate.candidate);
      localCandidates.push(candidate);
      flushCandidates();
    };
    for (const track of microphone.getAudioTracks()) rtc.addTrack(track, microphone);
    rtc.ontrack = event => {
      audio.srcObject = event.streams[0] || new MediaStream([event.track]);
      audio.play().catch(() => {});
    };
    rtc.onconnectionstatechange = () => {
      if (rtc?.connectionState === 'connected') {
        clearTimeout(connectionTimer);
        show('Sesli görüşme · ' + current?.name);
      }
      if (rtc?.connectionState === 'failed') close('Sesli bağlantı kurulamadı.');
    };
  }

  async function flushCandidates() {
    if (!current?.id || !rtc || flushing || !localCandidates.length) return;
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
      if (rtc !== connection || remoteCandidates.has(candidate.candidate)) continue;
      remoteCandidates.add(candidate.candidate);
      try { await connection.addIceCandidate(candidate); }
      catch { /* This route is unusable; other candidates can still connect. */ }
    }
  }

  async function localSdp(description) {
    await rtc.setLocalDescription(description);
    return rtc.localDescription.sdp;
  }

  function watchConnection() {
    clearTimeout(connectionTimer);
    const connection = rtc;
    connectionTimer = setTimeout(() => {
      if (rtc === connection && rtc?.connectionState !== 'connected') {
        close('Aramanın ses bağlantısı kurulamadı. İnternet bağlantını kontrol edip tekrar dene.');
      }
    }, 20000);
  }

  function iceForCall(id, fallback, useManaged) {
    if (!useManaged) return fallback;
    return api({view: 'call_ice', call: id}).then(result => result.ice).catch(() => fallback);
  }

  async function start(profile) {
    if (busy || current) throw new Error('Bir arama zaten devam ediyor.');
    busy = true;
    show(profile.first_name + ' aranıyor…');
    end.disabled = true;
    const capture = window.optiprofilOpenMicrophone().then(stream => ({stream}), error => ({error}));
    try {
      const result = await api(null, {action: 'call_start', peer: profile.id});
      current = {id: result.id, name: profile.first_name, status: 'ringing'};
      const ice = iceForCall(result.id, result.ice ?? iceServers, result.managed_turn);
      const {stream, error} = await capture;
      if (error) throw error;
      await newPeer(ice, stream);
      const offer = await localSdp(await rtc.createOffer());
      await api(null, {action: 'call_offer', id: result.id, offer});
      flushCandidates();
    } catch (error) {
      if (current?.id && !current.incoming) {
        await api(null, {action: 'call_end', id: current.id}).catch(() => {});
      }
      capture.then(({stream}) => stream?.getTracks().forEach(track => track.stop()));
      clear(window.optiprofilMicrophoneError(error));
    } finally {
      end.disabled = false;
      busy = false;
    }
  }

  async function test() {
    if (busy || current || !microphoneFree()) throw new Error('Önce mevcut aramayı veya kaydı bitir.');
    if (!navigator.mediaDevices?.getUserMedia) throw new Error('Bu cihazda mikrofon açılamadı.');
    busy = true;
    end.disabled = true;
    show('Mikrofon açılıyor…');
    try {
      setAppMusicPaused(true);
      microphone = await window.optiprofilOpenMicrophone();
      current = {local: true};
      audio.volume = .35;
      audio.srcObject = microphone;
      await audio.play();
      show('Kendi araman · Mikrofondan gelen sesi kulaklıkla dinleyebilirsin.');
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
    end.disabled = true;
    show('Sesli bağlantı kuruluyor…');
    try {
      await newPeer(iceForCall(incoming.id, iceServers, managedTurn));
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
      clear(window.optiprofilMicrophoneError(error));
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
    if (polling || busy || current?.local || (document.hidden && !current)) return;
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
      if (busy || current?.local) return;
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
      const entering = !current;
      const offerArrived = !current?.offer && !!call.offer;
      current = call;
      if ((entering || offerArrived) && call.incoming) {
        show(call.name + ' seni arıyor.' + (call.offer ? '' : ' Ses bağlantısı hazırlanıyor…'), true);
      }
      if (answerRequested === call.id && call.incoming && call.offer && call.status === 'ringing') {
        answerRequested = '';
        await answer();
        return;
      }
      if (rtc && !call.incoming && call.status === 'active' && call.answer && !rtc.remoteDescription) {
        show('Sesli bağlantı kuruluyor…');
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

  accept.addEventListener('click', answer);
  end.addEventListener('click', () => close());
  window.addEventListener('pagehide', () => {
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
