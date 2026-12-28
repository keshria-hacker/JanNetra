import { $, request } from './session.js';
import { element } from './review.js';

const desk = $('leadDesk');
const stage = $('leadStage');
const list = $('leadList');
const message = $('leadMessage');
const labels = { new: 'New', checking: 'Checking', closed: 'Closed' };
const outcomes = {
  documented: 'Observation supported by source',
  unconfirmed: 'Could not confirm',
  duplicate: 'Duplicate',
  unsafe: 'Unsafe · erase submitted content',
};
let generation = 0, next;

function reset() {
  generation++;
  list.replaceChildren();
  message.textContent = $('intake').textContent = '';
  for (const option of stage.options) option.text = labels[option.value];
  stage.value = 'new';
  next = null;
  $('leadMore').hidden = true;
}

function wait(value) {
  list.inert = stage.disabled = $('leadRefresh').disabled = $('leadMore').disabled = value;
}

function card(row) {
  const box = element('details');
  const lead = row.lead;
  box.append(element('summary', [row.received, row.agent, lead?.category || 'Content removed'].join(' · ')));
  if (lead) {
    // Source references are inert text. Never request the URL or interpret markup.
    for (const [label, value] of [
      ['Observation', lead.observation], ['What could explain it', lead.uncertainty],
      ['Source dated ' + lead.sourceDate, lead.sourceUrl], ['Where to look', lead.locator],
    ]) box.append(element('strong', label), element('p', value));
  }
  if (row.stage === 'closed') {
    box.append(element('p', outcomes[row.outcome], 'tag'));
    return box;
  }
  const form = element('form');
  const closing = row.stage === 'checking';
  const result = element('select');
  if (closing) {
    const label = element('label', 'Private outcome');
    result.required = true;
    result.add(new Option('Choose an outcome', ''));
    for (const [value, text] of Object.entries(outcomes)) result.add(new Option(text, value));
    label.append(result);
    const confirm = element('label', '', 'tick');
    const check = element('input');
    check.type = 'checkbox';
    check.required = true;
    confirm.append(check, 'I checked the source or recorded why it could not be used. No finding of guilt is implied.');
    form.append(label, confirm);
  }
  form.append(element('button', closing ? 'Close privately' : 'Start checking', 'primary'));
  form.onsubmit = async event => {
    event.preventDefault();
    if (list.inert || !desk.open) return;
    const current = ++generation;
    const body = { revision: row.revision, stage: closing ? 'closed' : 'checking' };
    if (closing) body.outcome = result.value;
    wait(true);
    message.textContent = 'Saving…';
    try {
      const response = await request('/admin/leads/' + row.id, { body });
      if (response && current === generation && desk.open)
        await load(false, closing ? 'Closed privately. ' : 'Moved to Checking. ');
    } catch {
      if (generation === current) message.textContent = 'Could not confirm the change. Refresh before trying again.';
    } finally {
      if (generation === current) wait(false);
    }
  };
  box.append(form);
  return box;
}

async function load(more = false, note = '') {
  const current = ++generation;
  wait(true);
  if (!more) {
    list.replaceChildren();
    $('leadMore').hidden = true;
  }
  message.textContent = 'Loading leads…';
  const query = new URLSearchParams({ stage: stage.value });
  if (more && next) query.set('after', next);
  try {
    const data = await request('/admin/leads?' + query);
    if (!data || generation !== current || !desk.open) return;
    for (const option of stage.options) option.text = labels[option.value] + ' (' + data.counts[option.value] + ')';
    $('intake').textContent = (data.enabled ? 'Intake open.' : 'Intake off.') + ' Leads expire 30 days after receipt. Nothing here can be published.';
    for (const row of data.items) list.append(card(row));
    next = data.next;
    $('leadMore').hidden = !next;
    message.textContent = note + (list.childElementCount ? 'Oldest first' : 'No leads in this stage.');
    if (!more) desk.scrollTop = 0;
  } catch {
    if (current === generation) message.textContent = 'Could not load leads. Refresh to try again.';
  } finally {
    if (current === generation) wait(false);
  }
}

desk.onclose = reset;
$('leads').onclick = () => { reset(); desk.showModal(); load(); };
stage.onchange = $('leadRefresh').onclick = () => load();
$('leadMore').onclick = () => load(true);
