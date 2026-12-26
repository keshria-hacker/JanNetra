'use strict';
// Clear keys left by the previous panel, including in tabs opened before the upgrade.
try { sessionStorage.removeItem('jnKey'); } catch { /* Storage can be disabled. */ }
const $ = id => document.getElementById(id);
const statuses = ['In review', 'Verified', 'Sent to authority', 'Action taken'];
const reasons = [
  ['privacy', 'Identifying details'], ['details', 'Insufficient detail'],
  ['duplicate', 'Similar report'], ['scope', 'Outside scope'], ['safety', 'Safety risk'],
];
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
  key = $('key').value = $('number').value = '';
  $('health').textContent = $('counts').textContent = '';
  $('deployment').open = false;
  $('deployment').hidden = true;
  $('checks').replaceChildren();
  $('number').dataset.last = '';
  $('show').dataset.last = $('show').value = 'todo';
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
    element('p', [report.office, report.amount && (/^[0-9]+$/.test(report.amount) ? '₹' + report.amount : report.amount), report.confirmations + ' confirmations',
      report.flags + ' flags'].filter(Boolean).join(' · ')),
  );
  if (report.appeal === 1) {
    box.prepend(element('p', 'Second review requested · Still private', 'appeal'));
    box.append(element('p', 'Recheck the submission independently. Publishing or keeping it hidden completes this review.'));
  }
  let inspected = !report.photoUrl;
  if (report.photoUrl) {
    const photo = action('View evidence photo', async () => {
      const blob = await request(report.photoUrl, undefined, true);
      if (!blob || !box.isConnected) return;
      const image = new Image();
      image.alt = 'Submitted evidence';
      image.onload = () => { inspected = true; };
      image.onerror = () => {
        URL.revokeObjectURL(image.src);
        photos.delete(image.src);
        image.replaceWith(photo);
        photo.textContent = 'Retry photo';
      };
      image.src = URL.createObjectURL(blob);
      photos.add(image.src);
      photo.replaceWith(image);
    });
    photo.className = 'evidence';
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
  const privateLabel = element('label', 'Reason for keeping private');
  const reason = element('select', '');
  reason.add(new Option('Choose a reason', ''));
  for (const [code, text] of reasons) reason.add(new Option(text, code));
  reason.value = report.reason || '';
  reason.onchange = () => { reason.setCustomValidity(''); changed(); };
  privateLabel.append(reason, element('span', 'Only the author and moderators can see this reason. Select Hide or Keep hidden to send it.'));
  const remaining = element('small', '');
  function changed() {
    remaining.textContent = note.value.length + ' / 500';
    box.toggleAttribute('data-edited', reason.value !== (report.reason || '') || status.selectedIndex !== report.status || note.value !== (report.officialResponse || ''));
  }
  status.onchange = note.oninput = changed;
  changed();
  response.append(remaining);
  const controls = element('div', '', 'row');
  const save = async (change, warning, ban = false) => {
    if (change.hidden === 1) {
      if (!reason.value) {
        reason.setCustomValidity('Choose a reason before keeping a report private.');
        reason.reportValidity();
        return;
      }
      change.reason = reason.value;
    } else if (!ban && change.hidden === undefined && reason.value !== (report.reason || '')) {
      reason.setCustomValidity('To send a reason, choose Hide or Keep hidden. Otherwise restore the original selection.');
      reason.reportValidity();
      return;
    }
    if (change.hidden === 0 && !inspected) {
      const button = box.querySelector('.evidence');
      if (!button) return;
      button.textContent = 'Review photo before publishing';
      button.focus();
      return;
    }
    if (warning && !confirm(warning)) return;
    const data = { revision: report.revision, status: status.selectedIndex, officialResponse: note.value, ...change };
    const buttons = box.querySelectorAll('button, select, textarea');
    buttons.forEach(b => b.disabled = true);
    const result = await request(path + (ban ? '/ban' : ''), ban ? {} : data);
    buttons.forEach(b => b.disabled = false);
    if (result && box.isConnected) {
      const photo = box.querySelector('img');
      if (photo) {
        URL.revokeObjectURL(photo.src);
        photos.delete(photo.src);
      }
      box.removeAttribute('data-edited');
      updateCounts();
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
  box.append(label, response, privateLabel, controls);
  return box;
}

async function updateCounts() {
  const counts = await request('/admin/counts');
  if (!counts || !key) return;
  $('counts').replaceChildren(...[['todo','Needs review'], ['appeals','Second reviews'], ['flagged','Flagged'], ['published','Published']].map(([field, label]) => {
    const item = element('div', label);
    item.prepend(element('strong', String(counts[field])));
    return item;
  }));
}

async function checkHealth() {
  if (!key || $('tools').hidden || document.hidden) return;
  const current = session;
  const health = await request('/admin/health');
  if (current !== session || !key) return;
  if (!health) {
    $('deployment').hidden = true;
    $('health').textContent = 'Health check unavailable';
    return;
  }
  const setup = health.deployment;
  $('deployment').hidden = !setup;
  if (setup) {
    const checks = [
      setup.testHost ? 'Test deployment. Use fictional reports only.' : 'Confirm the intended audience and retention policy before accepting reports.',
      setup.reviewFirst ? 'Reports start private and need approval.' : 'New reports publish immediately. Enable review first.',
      setup.hostedDatabase ? 'PostgreSQL configured. Verify a backup restore.' : 'SQLite is local. A temporary host can lose accounts and reports.',
      setup.hostedPhotos ? 'Private photo storage configured. Test photo recovery.' : 'Local uploads can disappear on redeploy.',
      setup.cloudRequired ? 'Startup requires both cloud stores.' : 'Cloud storage is optional at startup.',
      setup.updateTag ? 'Configured Android update notice · ' + setup.updateTag : 'No Android update notice configured.',
      'This panel uses a shared key. Restrict moderator access and set up individual sign-in with MFA before public intake.',
    ];
    $('checks').replaceChildren(...checks.map(text => element('li', text)));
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
  if (!$('number').reportValidity()) return;
  if (!append && $('list').querySelector('[data-edited]') && !confirm('Discard your unsaved review edits?')) {
    $('show').value = $('show').dataset.last;
    $('number').value = $('number').dataset.last;
    return;
  }
  if (!append) {
    clearQueue();
    $('number').dataset.last = $('number').value;
    $('show').dataset.last = $('show').value;
  }
  const query = new URLSearchParams({ show: $('show').value });
  if ($('number').dataset.last) query.set('id', $('number').dataset.last);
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
  if (!append) { checkHealth(); updateCounts(); }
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
$('number').onkeydown = event => { if (event.key === 'Enter') load(); };
$('more').onclick = () => load(true);
