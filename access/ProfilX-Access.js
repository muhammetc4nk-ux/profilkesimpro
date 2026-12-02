(() => {
  let pending = false;
  let accessDeadline;
  async function checkAccess() {
    if (pending || document.hidden) return;
    pending = true;
    try {
      const sentAt = performance.now();
      const response = await fetch('/session/android', { headers: {'X-ProfilX-Presence':'1'}, cache: 'no-store', redirect: 'error', signal: AbortSignal.timeout(8000) });
      if (response.status === 401) location.replace('/login');
      else if (!response.ok) location.replace('/account');
      else {
        const count = response.headers.get('X-ProfilX-Active-Count');
        window.setProfilXPresence?.(count);
        clearTimeout(accessDeadline);
        const value = response.headers.get('X-ProfilX-Access-Seconds');
        if (value !== null && /^\d+$/.test(value)) {
          const delay = Number(value) * 1000 - (performance.now() - sentAt);
          if (delay <= 2147483647) accessDeadline = setTimeout(() => location.replace('/login'), Math.max(0, delay));
        }
      }
    } catch (_) {
      window.setProfilXPresence?.(null);
      location.replace('/account');
    } finally {
      pending = false;
    }
  }
  window.addEventListener('pageshow', checkAccess);
  window.addEventListener('focus', checkAccess);
  document.addEventListener('visibilitychange', checkAccess);
  setInterval(checkAccess, 15000);
})();
