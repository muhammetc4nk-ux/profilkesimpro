(() => {
  const intro = document.querySelector('.balcony-login-intro');
  if (!intro || matchMedia('(prefers-reduced-motion: reduce)').matches) return;
  try {
    if (sessionStorage.getItem('profilx-login-intro')) return;
    sessionStorage.setItem('profilx-login-intro', '1');
  } catch (_) {}
  const dismiss = () => intro.remove();
  intro.addEventListener('click', dismiss, {once:true});
  intro.addEventListener('animationend', event => {
    if (event.target === intro) dismiss();
  });
  intro.hidden = false;
  setTimeout(dismiss, 2600);
})();

(() => {
  const brand = document.querySelector('.login-brand');
  if (!brand) return;

  const track = brand.querySelector('audio');
  const toggle = brand.querySelector('button');
  let energy;
  let frame = 0;

  function updateBeat() {
    const position = Math.floor(track.currentTime * 20);
    const bass = (energy?.[position] ?? 0) / 255;
    document.body.style.setProperty('--bass', Math.pow(bass, 0.65));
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
    document.body.style.setProperty('--bass', 0);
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
