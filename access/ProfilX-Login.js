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

  const credit = brand.querySelector('.login-music-credit');
  if (credit) {
    credit.textContent = 'INNA · Nirvana (Mert Hakan & Ilkay Sencan Remix) · Bass Boosted';
  }

  const track = brand.querySelector('audio');
  const toggle = brand.querySelector('button');
  let energy;
  let frame = 0;
  let manualToggle = false;

  function clearAutoplayRetry() {
    window.removeEventListener('click', playTrack, true);
    window.removeEventListener('keydown', playTrack, true);
  }

  function playTrack(event) {
    if (event?.key === 'Escape' || event?.target === toggle) return;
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
    const bass = (energy?.[position] ?? 0) / 255;
    document.body.style.setProperty('--bass', Math.pow(bass, 0.73));
    frame = requestAnimationFrame(updateBeat);
  }

  track.addEventListener('play', () => {
    clearAutoplayRetry();
    toggle.textContent = 'Müziği kapat';
    if (!energy) {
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

  playTrack();
})();
