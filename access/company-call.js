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
  let pendingId = new URLSearchParams(location.search).get('call') || '';

  function show(text, inbound = false) {
    label.textContent = text;
    accept.hidden = !inbound;
    accept.disabled = inbound && !current?.offer;
    end.textContent = inbound ? 'Reddet' : 'Kapat';
    box.hidden = false;
  }

  function clear(text = '') {
    if (rtc) rtc.close();
    rtc = null;
    microphone?.getTracks().forEach(track => track.stop());
    microphone = null;
    audio.srcObject = null;
    audio.volume = 1;
    current = null;
    lastPing = 0;
    box.hidden = true;
    if (text) announce(text);
  }

  async function newPeer(ice) {
    if (!navigator.mediaDevices?.getUserMedia || !window.RTCPeerConnection) {
      throw new Error('Bu cihazda sesli arama kullanılamıyor.');
    }
    microphone = await window.optiprofilOpenMicrophone();
    rtc = new RTCPeerConnection({iceServers: ice || []});
    for (const track of microphone.getAudioTracks()) rtc.addTrack(track, microphone);
    rtc.ontrack = event => {
      audio.srcObject = event.streams[0] || new MediaStream([event.track]);
      audio.play().catch(() => {});
    };
    rtc.onconnectionstatechange = () => {
      if (rtc?.connectionState === 'connected') show('Sesli görüşme · ' + current?.name);
      if (rtc?.connectionState === 'failed') close('Sesli bağlantı kurulamadı.');
    };
  }

  async function localSdp(description) {
    const peer = rtc;
    await peer.setLocalDescription(description);
    if (peer.iceGatheringState !== 'complete') await new Promise(resolve => {
      const done = () => {
        clearTimeout(timeout);
        peer.removeEventListener('icegatheringstatechange', check);
        resolve();
      };
      const check = () => { if (peer.iceGatheringState === 'complete') done(); };
      const timeout = setTimeout(done, 8000);
      peer.addEventListener('icegatheringstatechange', check);
      check();
    });
    const facts = peer.localDescription.sdp;
    if (!/^a=candidate:/m.test(facts)) throw new Error('Bu ağda sesli bağlantı kurulamadı.');
    return facts;
  }

  async function start(profile) {
    if (busy || current) throw new Error('Bir arama zaten devam ediyor.');
    busy = true;
    show(profile.first_name + ' aranıyor…');
    end.disabled = true;
    try {
      const setup = await api({view: 'calls'});
      if (setup.call) {
        current = setup.call;
        show(current.name + ' seni arıyor.' + (current.offer ? '' : ' Ses bağlantısı hazırlanıyor…'), true);
        return;
      }
      await newPeer(setup.ice);
      const result = await api(null, {action: 'call_start', peer: profile.id});
      current = {id: result.id, name: profile.first_name, status: 'ringing'};
      const offer = await localSdp(await rtc.createOffer());
      await api(null, {action: 'call_offer', id: result.id, offer});
    } catch (error) {
      if (current?.id && !current.incoming) {
        await api(null, {action: 'call_end', id: current.id}).catch(() => {});
      }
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
    const incoming = current;
    end.disabled = true;
    show('Sesli bağlantı kuruluyor…');
    try {
      const setup = await api({view: 'calls', call: incoming.id});
      if (setup.call?.status !== 'ringing') throw new Error('Bu arama artık cevaplanamıyor.');
      await newPeer(setup.ice);
      await rtc.setRemoteDescription({type: 'offer', sdp: setup.call.offer});
      const answer = await localSdp(await rtc.createAnswer());
      await api(null, {action: 'call_answer', id: incoming.id, answer});
      current = {...incoming, status: 'active'};
      showPeer(setup.call.profile);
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
      if (now - lastIdlePoll < 3500) return;
      lastIdlePoll = now;
    }
    polling = true;
    const id = current?.id || pendingId;
    pendingId = '';
    try {
      const result = await api({view: 'calls', ...(id ? {call: id} : {})});
      if (busy || current?.local) return;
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
      if ((entering || offerArrived) && call.incoming && call.status === 'ringing') {
        show(call.name + ' seni arıyor.' + (call.offer ? '' : ' Ses bağlantısı hazırlanıyor…'), true);
      }
      if (rtc && call.status === 'active' && Date.now() - lastPing >= 10000) {
        await api(null, {action: 'call_ping', id: call.id});
        lastPing = Date.now();
      }
      if (rtc && !call.incoming && call.status === 'active' && call.answer && !rtc.remoteDescription) {
        show('Sesli bağlantı kuruluyor…');
        await rtc.setRemoteDescription({type: 'answer', sdp: call.answer});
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
    openCall(id) {
      if (!current) pendingId = id;
      poll();
    },
    enable() {
      if (!interval) interval = setInterval(poll, 1700);
      poll();
    }
  };
};
