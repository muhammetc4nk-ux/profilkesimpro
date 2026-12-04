(() => {
  const intro = document.querySelector('.balcony-login-intro');
  const motion = matchMedia('(prefers-reduced-motion: reduce)');
  if (!intro || motion.matches) return;
  const previousPage = document.referrer && new URL(document.referrer);
  const navigation = performance.getEntriesByType('navigation')[0];
  if (intro.closest('[data-workspace-opening]') && navigation?.type === 'navigate'
      && previousPage?.origin === location.origin
      && /^(\/|\/login|\/account|\/app\/.*)$/.test(previousPage.pathname)) return;

  const duration = 30000;
  const main = intro.closest('main');
  const previousFocus = document.activeElement;
  let fallback;
  const dismiss = () => {
    clearTimeout(fallback);
    motion.removeEventListener('change', updateMotion);
    intro.remove();
    main.inert = false;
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
  main.inert = true;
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
  let energy;
  let frame = 0;
  let manualToggle = false;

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
    track.src = personalUrl || defaultSource;
    if (credit) credit.style.display = file ? 'none' : '';
    resetTrack.hidden = !file;
    status.textContent = file ? 'Kişisel müzik: ' + file.name : '';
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
    if (event?.key === 'Escape' || [toggle, selectTrack, resetTrack, chooser].includes(event?.target)) return;
    track.play().catch(error => {
      if (error.name === 'NotAllowedError' && !manualToggle) {
        window.addEventListener('click', playTrack, true);
        window.addEventListener('keydown', playTrack, true);
      } else {
        toggle.textContent = 'Müziği tekrar dene';
      }
    });
  }

  function updateBeat() {
    const position = Math.floor(track.currentTime * 20);
    const bass = personalUrl ? 0 : (energy?.[position] ?? 0) / 255;
    document.body.style.setProperty('--bass', Math.pow(bass, 0.73));
    frame = requestAnimationFrame(updateBeat);
  }

  track.addEventListener('play', () => {
    clearAutoplayRetry();
    toggle.textContent = 'Müziği kapat';
    if (!personalUrl && !energy) {
      fetch('/login-assets/energy.bin')
        .then(response => response.ok ? response.arrayBuffer() : null)
        .then(buffer => { if (buffer) energy = new Uint8Array(buffer); })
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

  toggle.addEventListener('click', () => {
    manualToggle = true;
    clearAutoplayRetry();
    if (!track.paused) {
      track.pause();
      return;
    }
    playTrack();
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
    playTrack();
  });
})();
