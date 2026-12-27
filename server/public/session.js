export const $ = id => document.getElementById(id);
const minute = 60_000;
const endpoint = '/admin/session';
const options = { redirect: 'error', mode: 'same-origin', credentials: 'omit', cache: 'no-store' };
let token = '', expires = 0, inactive = 0, covered = 0, timer;
let session = new AbortController();
let resetDesk;
export const active = () => !!token;

function lock(message = 'Panel locked.') {
  clearTimeout(timer);
  session.abort();
  session = new AbortController();
  if (token) {
    // Expiry still applies if the browser is closing or the service is offline.
    fetch(endpoint, { ...options, method: 'DELETE', keepalive: true,
      headers: { 'x-admin-session': token } }).catch(() => {});
  }
  token = $('key').value = '';
  covered = expires = inactive = 0;
  resetDesk();
  $('expiry').hidden = $('shield').hidden = true;
  $('desk').hidden = false;
  $('open').disabled = !window.isSecureContext;
  $('loginMessage').textContent = message;
}

function checkTime(activity = false) {
  if (!active()) return false;
  const now = Date.now();
  if (now >= Math.min(expires, inactive, covered || Infinity)) {
    lock('Session ended. Sign in again to continue.');
    return false;
  }
  if (activity && !covered) inactive = now + 10 * minute;
  clearTimeout(timer);
  const warning = expires - 2 * minute;
  $('expiry').hidden = now < warning;
  timer = setTimeout(() => checkTime(), Math.min(now < warning ? warning : expires, inactive, covered || Infinity) - now);
  return true;
}

function failure(status) {
  if (status === 409) return 'This report changed or cannot be published. Refresh before deciding.';
  if (status === 429) return 'Too many requests. Wait a minute, then try again.';
  if (status === 404) return 'This item is unavailable. Refresh the queue.';
  if (status === 400) return 'Check the report number and review fields.';
  return 'Could not confirm the result. Refresh before trying again.';
}

export async function request(path, { body, photo = false } = {}) {
  const { signal } = session;
  if (!checkTime() || signal.aborted || !path.startsWith(photo ? '/media/' : '/admin/')) return;
  const current = session;
  const controller = new AbortController();
  const abort = () => controller.abort();
  const timeout = setTimeout(abort, 45_000);
  signal.addEventListener('abort', abort);
  try {
    const response = await fetch(path, {
      ...options, signal: controller.signal, method: body ? 'POST' : 'GET',
      headers: { 'x-admin-session': token, ...(body && { 'content-type': 'application/json' }) },
      body: JSON.stringify(body),
    });
    if (signal.aborted || current !== session) return;
    if (response.status === 403) return lock('Session expired. Sign in again.');
    if (!response.ok) throw new Error(failure(response.status));
    const result = await (photo ? response.blob() : response.json());
    if (!signal.aborted && current === session && checkTime()) return result;
  } catch (error) {
    if (signal.aborted || current !== session) return;
    throw new Error(error.name === 'Error' ? error.message : 'Connection interrupted. Refresh before retrying.');
  } finally {
    clearTimeout(timeout);
    signal.removeEventListener('abort', abort);
  }
}

export function connect(ready, reset) {
  resetDesk = reset;
  if (!window.isSecureContext) {
    $('loginMessage').textContent = 'Use HTTPS or localhost to sign in.';
    return;
  }
  $('open').disabled = false;
  $('login').onsubmit = async event => {
    event.preventDefault();
    if ($('open').disabled) return;
    const current = session;
    $('open').disabled = true;
    $('loginMessage').textContent = 'Connecting… A sleeping server may take a minute.';
    const timeout = setTimeout(() => lock('Server did not respond. Please try again.'), 90_000);
    try {
      const headers = { 'x-admin-key': $('key').value.trim() };
      $('key').value = '';
      const pending = fetch(endpoint, { ...options, method: 'POST', headers, signal: current.signal });
      delete headers['x-admin-key'];
      const response = await pending;
      if (current !== session) return;
      if (!response.ok) return lock(response.status === 403 ? 'Access denied. Check the admin key.' : failure(response.status));
      const data = await response.json();
      if (current !== session) return;
      token = data.token;
      expires = Date.now() + data.lifetime;
      inactive = Date.now() + 10 * minute;
      checkTime();
      if (document.hidden) return lock();
      ready();
    } catch {
      if (current === session) lock('Could not connect. Check your network and try again.');
    } finally {
      clearTimeout(timeout);
    }
  };
  $('end').onclick = $('lock').onclick = () => lock();
  for (const event of ['pointerdown', 'keydown', 'scroll']) {
    window.addEventListener(event, () => checkTime(true), { passive: true, capture: true });
  }
  window.addEventListener('pagehide', () => lock());
  document.addEventListener('visibilitychange', () => {
    if (!active()) {
      if (document.hidden) $('key').value = '';
      return;
    }
    if (document.hidden && !covered) {
      covered = Date.now() + minute;
      for (const dialog of document.querySelectorAll('dialog[open]')) dialog.close();
      $('desk').hidden = true;
      $('shield').hidden = false;
    }
    if (checkTime() && !document.hidden && covered) $('resume').focus();
  });
  $('resume').onclick = () => {
    if (!checkTime()) return;
    covered = 0;
    $('desk').hidden = false;
    $('shield').hidden = true;
    checkTime(true);
    $('lock').focus();
  };
}

let prompt;
window.addEventListener('beforeinstallprompt', event => {
  event.preventDefault();
  prompt = event;
});
$('install').onclick = async () => {
  if (!prompt) return $('installHelp').showModal();
  const event = prompt;
  prompt = null;
  await event.prompt();
};
window.addEventListener('appinstalled', () => { $('install').hidden = true; });
