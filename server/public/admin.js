'use strict';
// Clear keys left by the previous panel, including in tabs opened before the upgrade.
try { sessionStorage.removeItem('jnKey'); } catch { /* Storage can be disabled. */ }
const $ = id => document.getElementById(id);
const statuses = ['In review', 'Verified', 'Sent to authority', 'Action taken'];
let key = '', cursor = '', timer, session = new AbortController();
const photos = new Set();

function clearQueue() {
  session.abort();
  session = new AbortController();
  for (const url of photos) URL.revokeObjectURL(url);
  photos.clear();
  cursor = '';
  $('more').hidden = true;
  $('list').replaceChildren();
}

function lock(message = 'Panel locked.') {
  clearTimeout(timer);
  clearQueue();
  key = $('key').value = '';
  $('tools').hidden = $('lock').hidden = true;
  $('login').hidden = false;
  $('message').textContent = message;
}

function touch() {
  clearTimeout(timer);
  if (key) timer = setTimeout(() => lock(), 600000);
}
for (const event of ['pointerdown', 'keydown', 'scroll']) window.addEventListener(event, touch);
window.addEventListener('pagehide', () => lock());
$('lock').onclick = () => lock();

async function request(path, body, photo = false) {
  const { signal } = session;
  try {
    const response = await fetch(path, {
      signal, redirect: 'error', cache: 'no-store', credentials: 'omit',
      method: body ? 'POST' : 'GET', body: JSON.stringify(body),
      headers: { 'x-admin-key': key, ...(body && { 'content-type': 'application/json' }) },
    });
    if (signal.aborted) return;
    if (response.status === 409) {
      $('message').textContent = 'This decision conflicts with the current report. Refresh before continuing.';
      return;
    }
    if (response.status === 403) return lock('Access denied. Check the admin key.');
    if (!response.ok) {
      $('message').textContent = response.status === 429 ? 'Too many requests. Try again in a minute.'
        : 'Request failed. Refresh the queue and check the report status.';
      return;
    }
    const result = await (photo ? response.blob() : response.json());
    if (!signal.aborted) return result;
  } catch {
    if (!signal.aborted) $('message').textContent = 'Connection interrupted. Refresh before retrying.';
  }
}

function element(tag, text, cls = '') {
  const node = document.createElement(tag);
  node.textContent = text;
  node.className = cls;
  return node;
}

function action(text, fn, cls) {
  const button = element('button', text, cls);
  button.onclick = async () => {
    button.disabled = true;
    try { await fn(); } finally { button.disabled = false; }
  };
  return button;
}

function card(report) {
  const box = element('article', '');
  const path = '/admin/reports/' + report.id;
  const visibility = report.hidden ? (report.reviewed ? 'Hidden' : 'Private') : 'Published';
  box.append(
    element('small', '#' + report.id + ' · ' + visibility + ' · ' + report.day),
    element('h2', report.city + ' / ' + report.category),
    element('p', report.body, 'story'),
    element('p', [report.office, report.amount && '₹' + report.amount, report.confirmations + ' confirmations',
      report.flags + ' flags'].filter(Boolean).join(' · ')),
  );
  if (report.photoUrl) {
    const photo = action('View evidence photo', async () => {
      const blob = await request(report.photoUrl, undefined, true);
      if (!blob || !box.isConnected) return;
      const image = new Image();
      image.alt = 'Submitted evidence';
      image.src = URL.createObjectURL(blob);
      photos.add(image.src);
      photo.replaceWith(image);
    });
    box.append(photo);
  }
  const status = element('select', '');
  statuses.forEach((name, index) => status.add(new Option(name, index)));
  status.selectedIndex = report.status;
  const label = element('label', 'Status ');
  label.append(status);
  const note = element('textarea', report.officialResponse || '');
  note.maxLength = 500;
  note.spellcheck = false;
  const response = element('label', 'Official response · public when published');
  response.append(note);
  const controls = element('div', '', 'row');
  const save = async (change, warning, ban = false) => {
    if (warning && !confirm(warning)) return;
    const data = { revision: report.revision, status: status.selectedIndex, officialResponse: note.value, ...change };
    const buttons = box.querySelectorAll('button');
    buttons.forEach(b => b.disabled = true);
    const result = await request(path + (ban ? '/ban' : ''), ban ? {} : data);
    buttons.forEach(b => b.disabled = false);
    if (result && box.isConnected) {
      const photo = box.querySelector('img');
      if (photo) {
        URL.revokeObjectURL(photo.src);
        photos.delete(photo.src);
      }
      box.replaceChildren(element('p', 'Report #' + report.id + ' updated.'));
      $('message').textContent = 'Saved. Refresh to see the latest queue.';
    }
  };
  controls.append(
    action(report.hidden ? 'Publish' : 'Keep public', () => save({ hidden: 0 },
      'Checked the text and any photo for identifying details? This makes the full report public and resolves flags.'), 'primary'),
    action('Save details', () => save({})),
    action(report.hidden ? 'Keep hidden' : 'Hide', () => save({ hidden: 1 }, 'Hide this report and resolve its flags?')),
    action('Ban author', () => save({}, 'Ban this account and hide all its reports? This cannot be undone here.', true), 'danger')
  );
  box.append(label, response, controls);
  return box;
}

async function checkHealth() {
  if (!key || $('tools').hidden || document.hidden) return;
  const health = await request('/admin/health');
  if (!health) {
    $('health').textContent = 'Health check unavailable';
    return;
  }
  const status = ok => ok ? 'connected' : 'unavailable';
  $('health').textContent = [
    health.databaseType + ' ' + status(health.database),
    health.photoStorage + ' ' + status(health.storage),
    'Checked ' + new Date(health.checkedAt).toLocaleTimeString(),
  ].join(' · ');
}
setInterval(checkHealth, 60000);

async function load(append = false) {
  if (!append) clearQueue();
  const query = new URLSearchParams({ show: $('show').value });
  if (cursor) query.set('before', cursor);
  $('more').hidden = true;
  $('message').textContent = 'Loading…';
  const rows = await request('/admin/queue?' + query);
  if (!rows) {
    if (cursor) $('more').hidden = false;
    return;
  }
  $('login').hidden = true;
  $('tools').hidden = $('lock').hidden = false;
  if (!append) checkHealth();
  $('list').append(...rows.map(card));
  $('message').textContent = rows.length ? '' : append ? 'End of queue.' : 'No reports in this view.';
  cursor = rows.at(-1)?.id;
  $('more').hidden = rows.length < 25;
}

$('login').onsubmit = event => {
  event.preventDefault();
  key = $('key').value.trim();
  $('key').value = '';
  touch();
  load();
};
$('show').onchange = $('reload').onclick = () => load();
$('more').onclick = () => load(true);
