(() => {
  const intro = document.querySelector('.balcony-login-intro');
  const motion = matchMedia('(prefers-reduced-motion: reduce)');
  if (!intro || motion.matches) return;
  try {
    if (sessionStorage.getItem('profilx-login-intro')) return;
    sessionStorage.setItem('profilx-login-intro', '1');
  } catch (_) {}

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
  const brand = document.querySelector('[data-music-player]');
  if (!brand) return;

  const track = brand.querySelector('audio');
  const toggle = brand.querySelector('[data-music-toggle]');
  const credit = brand.querySelector('[data-music-credit]');
  const motion = matchMedia('(prefers-reduced-motion: reduce)');
  let energy;
  let frame = 0;
  let glow = 0;

  if (credit) {
    fetch('/login-assets/music.json')
      .then(response => response.ok ? response.json() : null)
      .then(trackInfo => {
        if (trackInfo?.custom) credit.textContent = trackInfo.title + ' · ' + trackInfo.artist;
      }).catch(() => {});
  }

  function displayBeat(value) {
    document.body.style.setProperty('--bass', value);
    window.setBass?.(value);
  }

  function updateBeat() {
    const position = Math.floor(track.currentTime * 20);
    const bass = motion.matches ? 0 : Math.pow((energy?.[position] ?? 0) / 255, 0.73);
    glow += (bass - glow) * (bass > glow ? .55 : .23);
    displayBeat(glow);
    frame = requestAnimationFrame(updateBeat);
  }

  track.addEventListener('play', () => {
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
    glow = 0;
    displayBeat(0);
    toggle.textContent = 'Müziği aç';
  });

  toggle.addEventListener('click', () => {
    if (!track.paused) {
      track.pause();
      return;
    }
    track.play().catch(() => { toggle.textContent = 'Müziği tekrar dene'; });
  });
})();

(() => {
  const backdrop = document.querySelector('video[data-backdrop-src]');
  if (!backdrop) return;
  if (backdrop.classList.contains('login-backdrop')) document.body.prepend(backdrop);
  const motion = matchMedia('(prefers-reduced-motion: reduce)');
  function updatePlayback() {
    if (motion.matches || document.hidden) {
      backdrop.pause();
      return;
    }
    if (!backdrop.hasAttribute('src')) backdrop.src = backdrop.dataset.backdropSrc;
    backdrop.play().catch(() => {});
  }
  motion.addEventListener('change', updatePlayback);
  document.addEventListener('visibilitychange', updatePlayback);
  updatePlayback();
})();
