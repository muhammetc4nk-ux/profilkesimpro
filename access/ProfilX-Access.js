(() => {
  let pending = false;
  async function checkAccess() {
    if (pending) return;
    pending = true;
    try {
      const response = await fetch('/session/android', { cache: 'no-store', redirect: 'error', signal: AbortSignal.timeout(8000) });
      if (response.status === 401) location.replace('/login');
      if (!response.ok && response.status !== 401) location.replace('/account');
    } catch (_) {
      location.replace('/account');
    } finally {
      pending = false;
    }
  }
  window.addEventListener('pageshow', checkAccess);
  window.addEventListener('focus', checkAccess);
  setInterval(checkAccess, 60000);
})();
