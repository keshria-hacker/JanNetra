import './leads.js';
import { $, active, connect, request } from './session.js';
import { clearReview, element, review, state } from './review.js';

// Remove credentials left by legacy versions. The desk never persists a session.
try { sessionStorage.removeItem('jnKey'); } catch { /* Storage may be disabled. */ }
const compact = matchMedia('(max-width: 800px)');
let rows = [], selected, cursor, busy = false;
let filter = { show: 'todo', id: '' };
let generation = 0, countRequest = 0;
const views = [['todo', 'Needs review'], ['appeals', 'Second reviews'], ['flagged', 'Flagged'], ['visible', 'Published']];

function message(text = '') {
  $('message').textContent = text;
}

function wait(value) {
  busy = value;
  for (const id of ['tools', 'work']) {
    $(id).inert = value;
    $(id).setAttribute('aria-busy', String(value));
  }
}

function reset() {
  generation++;
  for (const dialog of document.querySelectorAll('dialog[open]')) dialog.close();
  wait(false);
  clearReview();
  selected = cursor = undefined;
  rows = [];
  filter = { show: 'todo', id: '' };
  $('show').value = 'todo';
  $('number').value = '';
  $('tools').hidden = $('lock').hidden = $('healthButton').hidden = $('work').hidden = true;
  $('welcome').hidden = false;
  $('work').classList.remove('reading');
  $('more').hidden = $('clear').hidden = true;
  for (const id of ['list', 'checks', 'health', 'counts', 'updated', 'message', 'total', 'viewTitle']) {
    $(id).replaceChildren();
  }
  $('healthButton').removeAttribute('data-ok');
  $('healthButton').querySelector('span').textContent = 'Server checks';
}

async function health() {
  if (!active() || document.hidden || $('desk').hidden) return;
  try {
    const h = await request('/admin/health');
    if (!h) return;
    const d = h.deployment;
    $('healthButton').dataset.ok = h.ok;
    $('healthButton').querySelector('span').textContent = h.ok ? 'Connected' : 'Check server';
    const status = ok => ok ? 'connected' : 'unavailable';
    $('health').textContent = [h.databaseType + ' ' + status(h.database),
      h.photoStorage + ' ' + status(h.storage), 'Checked ' + new Date(h.checkedAt).toLocaleTimeString()].join(' · ');
    const checks = [
      d.testHost ? 'Test deployment. Use fictional reports only.' : 'Confirm audience and retention before accepting reports.',
      d.reviewFirst ? 'Reports start private and need approval.' : 'New reports publish immediately. Enable review first.',
      d.hostedDatabase ? 'PostgreSQL configured. Verify a backup restore.' : 'SQLite is local. Temporary hosts can lose reports and accounts.',
      d.hostedPhotos ? 'Private photo storage configured. Test recovery.' : 'Local uploads can disappear on redeploy.',
      d.cloudRequired ? 'Startup requires both cloud stores.' : 'Cloud storage is optional at startup.',
      d.updateTag ? 'Android update notice · ' + d.updateTag : 'No Android update notice configured.',
      'Access uses a shared key. Restrict this desk and add individual sign-in with MFA before public intake.',
    ];
    $('checks').replaceChildren(...checks.map(text => element('li', text)));
  } catch {
    $('healthButton').dataset.ok = 'false';
    $('healthButton').querySelector('span').textContent = 'Check server';
    $('health').textContent = 'Server checks unavailable. Check your connection.';
    $('checks').replaceChildren();
  }
}

async function counts() {
  const current = generation;
  const order = ++countRequest;
  const numbers = await request('/admin/counts').catch(() => ({}));
  if (!numbers || current !== generation || order !== countRequest) return;
  $('counts').replaceChildren(...views.map(([view, label]) => {
    const button = element('button', label);
    button.prepend(element('strong', String(numbers[view === 'visible' ? 'published' : view] ?? '–')));
    button.setAttribute('aria-pressed', String(view === filter.show && !filter.id));
    button.onclick = () => load({ show: view, id: '' });
    return button;
  }));
}

function discard() {
  return !$('detail').querySelector('[data-edited]') || confirm('Discard unsaved status or response changes?');
}

function select(row, focus = true) {
  if (selected === row && row) return;
  if (!discard()) return;
  selected = row;
  $('work').classList.toggle('reading', !!row);
  for (const item of $('list').children) item.setAttribute('aria-current', String(item.dataset.id === String(row?.id)));
  if (row) {
    review(row, save);
    if (focus) {
      $('detail').querySelector('h2').focus({ preventScroll: true });
      if (compact.matches) window.scrollTo(0, 0);
      else if ($('review').getBoundingClientRect().top < 80) $('review').scrollIntoView({ block: 'start' });
    }
  } else {
    clearReview();
    if (focus) {
      $('viewTitle').focus({ preventScroll: true });
      window.scrollTo(0, 0);
    }
  }
}

function render() {
  $('total').textContent = rows.length + ' loaded';
  $('viewTitle').textContent = filter.id ? 'Search results' : $('show').selectedOptions[0].text;
  const entries = rows.map(row => {
    const item = element('button', '', 'entry');
    item.dataset.id = row.id;
    item.setAttribute('aria-current', String(selected === row));
    const top = element('span', '', 'row');
    top.append(element('span', '#' + row.id), element('span', state(row), 'tag'), element('time', row.day));
    const area = row.city === 'Other city' ? 'No specific area' : row.city;
    item.append(top, element('strong', row.category), element('span', area));
    if (row.flags || row.photoUrl) item.append(element('small',
      [row.flags && row.flags + (row.flags === 1 ? ' flag' : ' flags'), row.photoUrl && 'Photo'].filter(Boolean).join(' · ')));
    item.onclick = () => select(row);
    return item;
  });
  $('list').replaceChildren(...entries);
  if (!rows.length) {
    const empty = element('div', '', 'empty');
    empty.append(element('strong', filter.id ? 'Report not found' : cursor ? 'No more on this page' : 'No reports in this view'),
      element('p', cursor ? 'Load older reports to continue.' : filter.id ? 'Check the number or clear the search.' : 'Choose another view or refresh later.'));
    $('list').append(empty);
  }
  $('more').hidden = !cursor;
  if (!selected && !compact.matches && rows.length) select(rows[0], false);
}

function setFilters() {
  $('show').value = filter.show;
  $('number').value = filter.id;
  $('clear').hidden = !filter.id;
}

async function load(next = filter, append = false, success = '') {
  if (busy || !active()) return;
  if (!append && !discard()) return setFilters();
  if (!append) {
    selected = cursor = undefined;
    rows = [];
    clearReview();
    $('work').classList.remove('reading');
    $('list').replaceChildren();
    $('work').hidden = true;
    filter = next;
    setFilters();
    $('updated').textContent = '';
    counts();
  }
  const current = generation;
  wait(true);
  message('Loading queue…');
  const query = new URLSearchParams({ show: filter.show });
  if (filter.id) query.set('id', filter.id);
  if (append && cursor) query.set('before', cursor);
  try {
    const page = await request('/admin/queue?' + query);
    if (!page || current !== generation) return;
    rows.push(...page);
    cursor = page.length === 25 ? page.at(-1).id : null;
    $('work').hidden = false;
    render();
    $('updated').textContent = 'Loaded ' + new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
    message(success || (append && !page.length ? 'End of queue.' : ''));
    if (success) $('message').scrollIntoView({ block: 'center' });
  } catch (error) {
    message([success, error.message].filter(Boolean).join(' '));
  } finally {
    if (current === generation) wait(false);
  }
}

async function save(row, data, kind) {
  if (busy || selected !== row || !active() || !navigator.onLine) return;
  wait(true);
  const current = generation;
  message('Saving decision…');
  const ban = kind === 'ban';
  try {
    const result = await request('/admin/reports/' + row.id + (ban ? '/ban' : ''), { body: data });
    if (!result || current !== generation) return;
    const success = 'Report #' + row.id + ' updated.';
    clearReview();
    selected = undefined;
    $('work').classList.remove('reading');
    wait(false);
    if (ban || kind === 'details' || rows.length === 1 || !['todo', 'appeals', 'flagged'].includes(filter.show)) {
      return await load(filter, false, success + (ban ? ' Account banned.' : ''));
    }
    // Keep other reviews in place. Never auto-submit or retry a decision.
    rows = rows.filter(other => other !== row);
    render();
    counts();
    message(success + ' Refresh to see the latest queue.');
    $('viewTitle').focus({ preventScroll: true });
    $('message').scrollIntoView({ block: 'center' });
  } catch (error) {
    message(error.message);
    $('message').scrollIntoView({ block: 'center' });
  } finally {
    if (current === generation) wait(false);
  }
}

$('back').onclick = () => select(null);
$('show').onchange = () => load({ show: $('show').value, id: '' });
$('lookup').onsubmit = event => {
  event.preventDefault();
  const id = $('number').value;
  load({ show: id ? 'all' : filter.show, id });
};
$('reload').onclick = () => { health(); load(); };
$('clear').onclick = () => load({ show: 'todo', id: '' });
$('more').onclick = () => load(filter, true);
$('healthButton').onclick = () => { $('healthDialog').showModal(); health(); };
compact.onchange = () => {
  if (!compact.matches && !selected && rows.length) select(rows[0], false);
};
// Browser connectivity is only a hint. Never replay a failed write on reconnect.
function connection() {
  $('offline').hidden = navigator.onLine;
  if (!active()) return;
  if (navigator.onLine) {
    health();
    message('Back online. Refresh to check for changes.');
  } else {
    $('decision').close();
    $('healthButton').dataset.ok = 'false';
    $('healthButton').querySelector('span').textContent = 'Offline';
  }
}
connection();
window.addEventListener('offline', connection);
window.addEventListener('online', connection);
setInterval(health, 60_000);
connect(() => {
  $('welcome').hidden = true;
  $('loginMessage').textContent = '';
  $('tools').hidden = $('lock').hidden = $('healthButton').hidden = false;
  health();
  load();
}, reset);
