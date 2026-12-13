(() => {
  const intro = document.querySelector('.balcony-login-intro');
  const motion = matchMedia('(prefers-reduced-motion: reduce)');
  if (!intro || motion.matches) return;

  function showIntro() {
    if (document.hidden) return;
    document.removeEventListener('visibilitychange', showIntro);
    const workspace = intro.classList.contains('profilx-web-intro');
    if (!workspace) {
      try {
        if (sessionStorage.getItem('profilx.intro.shown')) return;
        sessionStorage.setItem('profilx.intro.shown', '1');
      } catch (_) {}
    }

    const duration = workspace ? 8200 : 30000;
    const main = intro.closest('main');
    const previousFocus = document.activeElement;
    const skip = intro.querySelector('.intro-skip');
    const buttons = [...intro.querySelectorAll('button')];
    let fallback;
    const dismissWhenHidden = () => { if (document.hidden) dismiss(); };
    const updateMotion = event => { if (event.matches) dismiss(); };
    function dismiss() {
      clearTimeout(fallback);
      motion.removeEventListener('change', updateMotion);
      document.removeEventListener('visibilitychange', dismissWhenHidden);
      window.removeEventListener('pagehide', dismiss);
      intro.remove();
      if (main) main.inert = false;
      if (document.hidden) return;
      const focus = previousFocus === document.body && workspace
        ? document.getElementById('drawingToProductionTab') : previousFocus;
      if (focus instanceof HTMLElement) focus.focus({preventScroll: true});
    }

    intro.style.setProperty('--intro-duration', duration + 'ms');
    (workspace ? skip : intro).addEventListener('click', dismiss, {once: true});
    intro.addEventListener('keydown', event => {
      if (event.key === 'Escape') dismiss();
      if (event.key !== 'Tab') return;
      event.preventDefault();
      const index = buttons.indexOf(document.activeElement) + (event.shiftKey ? -1 : 1);
      buttons[(index + buttons.length) % buttons.length].focus();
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
    skip.focus({preventScroll: true});
    fallback = setTimeout(dismiss, duration + 250);
  }

  if (document.hidden) document.addEventListener('visibilitychange', showIntro);
  else showIntro();
})();

(() => {
  const brand = document.querySelector('.login-brand, [data-opening-music]');
  if (!brand) return;

  const track = brand.querySelector('audio');
  const cue = Number(track.dataset.startAt);
  const controls = new Set([brand.querySelector('button'), ...document.querySelectorAll('[data-music-toggle]')]);
  controls.delete(null);
  let bundledBass;
  let bassLoad;
  let frame = 0;
  let stoppedForPage = false;
  let wanted = true;
  try { wanted = localStorage.getItem('profilx.music.enabled') !== '0'; } catch (_) {}
  if (cue > 0) track.currentTime = cue;

  function syncControls(playing, caption=playing ? 'Müziği kapat' : 'Müziği aç') {
    for (const control of controls) {
      control.textContent = caption;
      control.setAttribute('aria-pressed', String(playing));
    }
  }

  function clearAutoplayRetry() {
    window.removeEventListener('click', retryFromGesture, true);
    window.removeEventListener('keydown', retryFromGesture, true);
  }

  function retryFromGesture(event) {
    if (event.type === 'keydown' && event.key !== 'Enter' && event.key !== ' ') return;
    if (event.target instanceof Element && controls.has(event.target.closest('button'))) return;
    playTrack();
  }

  function playTrack() {
    if (!wanted || document.hidden || stoppedForPage || !track.paused) return;
    track.play().catch(error => {
      if (!wanted || !track.paused || document.hidden || stoppedForPage || error.name === 'AbortError') return;
      if (error.name === 'NotAllowedError') {
        window.addEventListener('click', retryFromGesture, true);
        window.addEventListener('keydown', retryFromGesture, true);
      } else {
        syncControls(false, 'Müziği tekrar dene');
      }
    });
  }

  function setBeat(value) {
    document.body.style.setProperty('--bass', value);
    window.setBass?.(value);
  }

  function sampleBeat() {
    const position = Math.floor(track.currentTime * 20);
    const bass = (bundledBass?.[position] ?? 0) / 255;
    setBeat(Math.pow(bass, 0.73));
  }

  function updateBeat() {
    sampleBeat();
    frame = requestAnimationFrame(updateBeat);
  }

  function stopBeat() {
    cancelAnimationFrame(frame);
    frame = 0;
    setBeat(0);
  }

  track.addEventListener('playing', () => {
    if (!wanted || document.hidden || stoppedForPage) { track.pause(); return; }
    clearAutoplayRetry();
    syncControls(true);
    if (!bundledBass && !bassLoad) {
      bassLoad = fetch('/login-assets/energy.bin')
        .then(response => response.ok ? response.arrayBuffer() : null)
        .then(buffer => {
          if (!buffer) return;
          bundledBass = new Uint8Array(buffer);
          if (!track.paused && !track.seeking && !document.hidden) sampleBeat();
        })
        .catch(() => {})
        .finally(() => { bassLoad = null; });
    }
    if (!frame) updateBeat();
  });

  track.addEventListener('timeupdate', () => {
    if (!track.paused && !track.seeking && !document.hidden) sampleBeat();
  });
  track.addEventListener('waiting', stopBeat);
  track.addEventListener('pause', () => { stopBeat(); syncControls(false); });
  track.addEventListener('error', () => { stopBeat(); syncControls(false, 'Müziği tekrar dene'); });

  function pauseTrack() {
    clearAutoplayRetry();
    track.pause();
    stopBeat();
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

  for (const control of controls) control.addEventListener('click', () => {
    wanted = track.paused;
    try { localStorage.setItem('profilx.music.enabled', wanted ? '1' : '0'); } catch (_) {}
    if (wanted) {
      if (track.error) {
        track.load();
        if (cue > 0) track.currentTime = cue;
      }
      playTrack();
    } else pauseTrack();
  });

  syncControls(false);
  playTrack();
})();
