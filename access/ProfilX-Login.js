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
