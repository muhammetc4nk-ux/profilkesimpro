(() => {
  const intro = document.querySelector('.balcony-login-intro');
  const motion = matchMedia('(prefers-reduced-motion: reduce)');
  if (!intro || motion.matches) return;
  if (document.hidden) return;
  try {
    if (sessionStorage.getItem('profilx.intro.shown')) return;
    sessionStorage.setItem('profilx.intro.shown', '1');
  } catch (_) {}

  const duration = 30000;
  const main = intro.closest('main');
  const previousFocus = document.activeElement;
  let fallback;
  const dismissWhenHidden = () => { if (document.hidden) dismiss(); };
  const dismiss = () => {
    clearTimeout(fallback);
    motion.removeEventListener('change', updateMotion);
    document.removeEventListener('visibilitychange', dismissWhenHidden);
    window.removeEventListener('pagehide', dismiss);
    intro.remove();
    if (main) main.inert = false;
    if (previousFocus instanceof HTMLElement) previousFocus.focus({preventScroll: true});
  };
  const updateMotion = event => {
    if (event.matches) dismiss();
  };

  intro.style.setProperty('--intro-duration', duration + 'ms');
  intro.addEventListener('click', dismiss, {once: true});
  intro.addEventListener('keydown', event => {
    if (event.key === 'Escape') dismiss();
  });
  intro.addEventListener('animationend', event => {
    if (event.target === intro && event.animationName === 'intro-cover') dismiss();
  });
  motion.addEventListener('change', updateMotion);
  document.body.append(intro);
  if (main) main.inert = true;
  document.addEventListener('visibilitychange', dismissWhenHidden);
  window.addEventListener('pagehide', dismiss);
  intro.hidden = false;
  intro.querySelector('.intro-skip').focus({preventScroll: true});
  fallback = setTimeout(dismiss, duration + 250);
})();

(() => {
  const brand = document.querySelector('.login-brand, [data-opening-music]');
  if (!brand) return;

  const track = brand.querySelector('audio');
  const toggle = brand.querySelector('button');
  const defaultSource = track.getAttribute('src');
  const credit = brand.querySelector('.login-music-credit');
  const chooser = document.createElement('input');
  chooser.type = 'file';
  chooser.accept = '.mp3,audio/mpeg';
  chooser.hidden = true;
  const selectTrack = document.createElement('button');
  selectTrack.type = 'button';
  selectTrack.textContent = 'Açılış müziği seç';
  const resetTrack = document.createElement('button');
  resetTrack.type = 'button';
  resetTrack.textContent = 'Varsayılana dön';
  resetTrack.hidden = true;
  const status = document.createElement('small');
  status.setAttribute('role', 'status');
  toggle.after(selectTrack, resetTrack, chooser, status);
  let personalUrl = '';
  let bundledBass;
  let personalBass;
  let frame = 0;
  let ready = false;
  let stoppedForPage = false;
  let wanted = true;
  try { wanted = localStorage.getItem('profilx.music.enabled') !== '0'; } catch (_) {}

  function storedTrack(file) {
    return new Promise((resolve, reject) => {
      const open = indexedDB.open('profilx-local-opening-music', 1);
      open.onupgradeneeded = () => open.result.createObjectStore('settings');
      open.onerror = () => reject(open.error);
      open.onsuccess = () => {
        const database = open.result;
        const reading = file === undefined;
        const transaction = database.transaction('settings', reading ? 'readonly' : 'readwrite');
        const store = transaction.objectStore('settings');
        const request = reading ? store.get('track')
          : file === null ? store.delete('track') : store.put(file, 'track');
        transaction.oncomplete = () => {
          database.close();
          resolve(request.result);
        };
        transaction.onabort = () => {
          database.close();
          reject(transaction.error);
        };
      };
    });
  }

  function setTrack(file) {
    track.pause();
    if (personalUrl) URL.revokeObjectURL(personalUrl);
    personalUrl = file ? URL.createObjectURL(file) : '';
    personalBass = undefined;
    const source = personalUrl;
    if (source) analyzeBass(file).then(result => {
      if (personalUrl === source) personalBass = result;
    }).catch(() => {
      if (personalUrl === source) status.textContent = 'Müzik seçildi. Bas analizi kullanılamıyor.';
    });
    track.src = personalUrl || defaultSource;
    if (credit) credit.style.display = file ? 'none' : '';
    resetTrack.hidden = !file;
    status.textContent = file ? 'Kişisel müzik: ' + file.name : '';
  }

  async function analyzeBass(file) {
    const DecodeContext = window.OfflineAudioContext || window.webkitOfflineAudioContext;
    if (!DecodeContext) throw Error('Audio decoding unavailable');
    const rate = 8000;
    const context = new DecodeContext(1, 1, rate);
    const audio = await context.decodeAudioData(await file.arrayBuffer());
    const channels = Array.from({length: audio.numberOfChannels}, (_, channel) => audio.getChannelData(channel));
    const samplesPerWindow = audio.sampleRate / 20;
    const peaks = new Float32Array(Math.ceil(audio.length / samplesPerWindow));
    const smoothing = 1 - Math.exp(-2 * Math.PI * 125 / audio.sampleRate);
    let low = 0;
    let max = .02;
    for (let sample = 0; sample < audio.length; sample++) {
      let mono = 0;
      for (const channel of channels) mono += channel[sample];
      low += smoothing * (mono / channels.length - low);
      const window = Math.floor(sample / samplesPerWindow);
      peaks[window] = Math.max(peaks[window], Math.abs(low));
      max = Math.max(max, peaks[window]);
    }
    return Uint8Array.from(peaks, peak => Math.round(255 * Math.min(1, peak / (.78 * max))));
  }

  async function saveTrack(file) {
    selectTrack.disabled = true;
    resetTrack.disabled = true;
    try {
      await storedTrack(file);
      setTrack(file);
      playTrack();
    } catch {
      status.textContent = 'Müzik bu tarayıcıya kaydedilemedi.';
    } finally {
      selectTrack.disabled = false;
      resetTrack.disabled = false;
    }
  }

  selectTrack.addEventListener('click', () => chooser.click());
  resetTrack.addEventListener('click', () => saveTrack(null));
  chooser.addEventListener('change', () => {
    const file = chooser.files[0];
    chooser.value = '';
    if (file) saveTrack(file);
  });

  function clearAutoplayRetry() {
    window.removeEventListener('click', playTrack, true);
    window.removeEventListener('keydown', playTrack, true);
  }

  function playTrack(event) {
    if (!ready || !wanted || document.hidden || stoppedForPage) return;
    if (event?.key === 'Escape' || [toggle, selectTrack, resetTrack, chooser].includes(event?.target)) return;
    track.play().catch(error => {
      if (!wanted || document.hidden || stoppedForPage || error.name === 'AbortError') return;
      if (error.name === 'NotAllowedError' && wanted && !document.hidden && !stoppedForPage) {
        window.addEventListener('click', playTrack, true);
        window.addEventListener('keydown', playTrack, true);
      } else {
        toggle.textContent = 'Müziği tekrar dene';
      }
    });
  }

  function updateBeat() {
    const position = Math.floor(track.currentTime * 20);
    const bass = ((personalUrl ? personalBass : bundledBass)?.[position] ?? 0) / 255;
    document.body.style.setProperty('--bass', Math.pow(bass, 0.73));
    frame = requestAnimationFrame(updateBeat);
  }

  track.addEventListener('play', () => {
    if (!wanted || document.hidden || stoppedForPage) { track.pause(); return; }
    clearAutoplayRetry();
    toggle.textContent = 'Müziği kapat';
    if (!personalUrl && !bundledBass) {
      fetch('/login-assets/energy.bin')
        .then(response => response.ok ? response.arrayBuffer() : null)
        .then(buffer => { if (buffer) bundledBass = new Uint8Array(buffer); })
        .catch(() => {});
    }
    cancelAnimationFrame(frame);
    updateBeat();
  });

  track.addEventListener('pause', () => {
    cancelAnimationFrame(frame);
    document.body.style.setProperty('--bass', 0);
    toggle.textContent = 'Müziği aç';
  });

  function pauseTrack() {
    clearAutoplayRetry();
    track.pause();
  }

  document.addEventListener('visibilitychange', () => {
    if (document.hidden) pauseTrack();
    else playTrack();
  });
  window.addEventListener('pagehide', () => {
    stoppedForPage = true;
    pauseTrack();
  });
  window.addEventListener('pageshow', () => {
    stoppedForPage = false;
    playTrack();
  });

  toggle.addEventListener('click', () => {
    wanted = track.paused;
    try { localStorage.setItem('profilx.music.enabled', wanted ? '1' : '0'); } catch (_) {}
    if (wanted) playTrack();
    else pauseTrack();
  });

  selectTrack.disabled = true;
  toggle.disabled = true;
  storedTrack().then(file => {
    if (file) setTrack(file);
  }).catch(() => {
    status.textContent = 'Kişisel müzik ayarına erişilemedi.';
  }).finally(() => {
    selectTrack.disabled = false;
    toggle.disabled = false;
    ready = true;
    playTrack();
  });
})();
