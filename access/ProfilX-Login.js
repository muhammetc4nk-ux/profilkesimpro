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
  let bundledBass;
  let frame = 0;
  let stoppedForPage = false;
  let wanted = true;
  try { wanted = localStorage.getItem('profilx.music.enabled') !== '0'; } catch (_) {}

  function clearAutoplayRetry() {
    window.removeEventListener('click', playTrack, true);
    window.removeEventListener('keydown', playTrack, true);
  }

  function playTrack(event) {
    if (!wanted || document.hidden || stoppedForPage) return;
    if (event?.key === 'Escape' || toggle === event?.target) return;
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
    const bass = (bundledBass?.[position] ?? 0) / 255;
    document.body.style.setProperty('--bass', Math.pow(bass, 0.73));
    frame = requestAnimationFrame(updateBeat);
  }

  track.addEventListener('play', () => {
    if (!wanted || document.hidden || stoppedForPage) { track.pause(); return; }
    clearAutoplayRetry();
    toggle.textContent = 'Müziği kapat';
    if (!bundledBass) {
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

  playTrack();
})();
