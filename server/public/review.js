import { $, request } from './session.js';

const statuses = ['In review', 'Verified', 'Sent to authority', 'Action taken'];
const reasons = [
  ['privacy', 'Identifying details'], ['details', 'Insufficient detail'],
  ['duplicate', 'Similar report'], ['scope', 'Outside scope'], ['safety', 'Safety risk'],
];

export function element(tag, text = '', cls = '') {
  const node = document.createElement(tag);
  node.textContent = text;
  node.className = cls;
  return node;
}

function button(text, handler, cls = '') {
  const node = element('button', text, cls);
  node.type = 'button';
  node.onclick = handler;
  return node;
}

export function state(report) {
  if (report.privateOnly) return report.reviewed ? 'Reviewed privately' : 'Reviewers only';
  if (report.appeal === 1) return 'Second review';
  if (!report.hidden) return 'Published';
  return report.reviewed ? 'Hidden' : 'Private';
}

let photoUrl;
export function clearReview() {
  $('decision').close();
  $('decision').replaceChildren();
  $('detail').replaceChildren();
  if (photoUrl) URL.revokeObjectURL(photoUrl);
  photoUrl = null;
}

export function review(report, onSave) {
  clearReview();
  const box = element('article');
  const title = element('h2', report.category);
  title.tabIndex = -1;
  const heading = element('div', '', 'row');
  heading.append(element('strong', 'Report #' + report.id), element('span', state(report), 'tag'),
    element('time', report.day, 'hint'));
  const amount = /^[0-9]+$/.test(report.amount) ? '₹' + report.amount : report.amount;
  const area = report.city === 'Other city' ? 'No specific area' : report.city;
  box.append(heading, title, element('p', [area, report.office, amount].filter(Boolean).join(' · '), 'meta'),
    element('p', report.body, 'story'));
  const info = element('p', report.confirmations + ' confirmations · ' + report.flags + ' flags', 'hint');
  if (report.privateOnly) {
    box.append(element('p', 'The author chose reviewers only. Keep the text and photo private. Recording an outcome does not verify the claim.', 'notice'));
  } else box.append(info);
  const choices = report.privateOnly ? [['recorded', 'Reviewed privately'], ...reasons] : reasons;
  if (report.appeal === 1) {
    box.append(element('p', 'Review this independently. Publishing or keeping it hidden completes the second review.', 'notice'));
  }
  const previous = choices.find(([code]) => code === report.reason);
  if (previous) box.append(element('p', 'Private reason · ' + previous[1], 'hint'));

  let inspected = !report.photoUrl;
  const publish = button(report.hidden ? 'Publish' : 'Keep public', () => decide('publish'), 'primary');
  publish.disabled = !inspected;
  if (report.photoUrl) {
    const evidence = element('div', '', 'evidence');
    const hint = element('p', report.privateOnly ? 'For private review only.' : 'Inspect the photo to enable publication.', 'hint');
    hint.setAttribute('role', 'status');
    const view = button('View evidence photo', async () => {
      view.disabled = true;
      hint.textContent = 'Loading photo…';
      try {
        const file = await request(report.photoUrl, { photo: true });
        if (!file || !box.isConnected) return;
        const image = new Image();
        image.alt = 'Submitted evidence';
        photoUrl = image.src = URL.createObjectURL(file);
        await image.decode();
        if (!box.isConnected) return;
        if (report.privateOnly) return evidence.replaceChildren(image);
        const check = element('input');
        check.type = 'checkbox';
        check.onchange = () => {
          inspected = check.checked;
          publish.disabled = !inspected;
        };
        const label = element('label', '', 'tick');
        label.append(check, 'I inspected the entire photo for identifying details.');
        evidence.replaceChildren(image, label);
      } catch {
        if (!box.isConnected) return;
        if (photoUrl) URL.revokeObjectURL(photoUrl);
        photoUrl = null;
        hint.textContent = 'Photo unavailable. Try again.';
        view.disabled = false;
      }
    });
    evidence.append(view, hint);
    box.append(evidence);
  }

  const editor = element('details', '', 'editor');
  const summary = element('summary', 'Status and response');
  const currentStatus = element('span');
  summary.append(currentStatus);
  editor.open = Boolean(report.officialResponse);
  const status = element('select');
  statuses.forEach((name, i) => status.add(new Option(name, i)));
  status.value = report.status;
  const statusLabel = element('label', 'Report status');
  statusLabel.append(status);
  const note = element('textarea', report.officialResponse || '');
  note.maxLength = 500;
  note.spellcheck = false;
  note.autocomplete = 'off';
  note.rows = 3;
  note.placeholder = 'Optional. Leave out private notes and names.';
  const remaining = element('small');
  const response = element('label', 'Official response');
  response.append(remaining, element('span', 'Public when published', 'hint'), note);
  const changes = element('div', '', 'changes');
  const save = button('Save details', () => decide('details'));
  function changed() {
    currentStatus.textContent = statuses[status.selectedIndex];
    remaining.textContent = note.value.length + ' / 500';
    const edited = status.selectedIndex !== report.status || note.value !== (report.officialResponse || '');
    box.toggleAttribute('data-edited', edited);
    save.disabled = !edited;
  }
  status.onchange = note.oninput = changed;
  changed();
  changes.append(statusLabel, response, save);
  editor.append(summary, changes);
  const ban = element('details');
  ban.append(element('summary', 'Account actions'), button('Ban author', () => decide('ban'), 'danger'));
  const controls = element('div', '', 'controls');
  const hideLabel = report.privateOnly ? 'Record outcome' : report.hidden ? 'Keep hidden' : 'Hide';
  controls.append(button(hideLabel, () => decide('hide'), report.privateOnly ? 'primary' : ''));
  if (!report.privateOnly) {
    controls.append(publish);
    box.append(editor);
  }
  box.append(ban, controls);
  $('detail').append(box);

  function decide(kind) {
    if (!navigator.onLine || (kind === 'publish' && !inspected)) return;
    const dialog = $('decision');
    const form = element('form');
    const labels = { publish: publish.textContent, hide: hideLabel,
      details: 'Save details', ban: 'Ban author' };
    const h = element('h2', labels[kind] + ' · #' + report.id);
    h.id = 'decisionTitle';
    form.append(h);
    const data = { revision: report.revision };
    const reason = element('select');
    if (kind === 'ban') {
      form.append(element('p', 'This blocks the author and hides all their reports. You cannot undo it here. Unsaved edits will be lost.'));
      const confirm = element('label', 'Type the report number without # to confirm');
      const number = element('input');
      number.required = true;
      number.inputMode = 'numeric';
      number.autocomplete = 'off';
      number.pattern = String(report.id);
      confirm.append(number);
      form.append(confirm);
    } else {
      if (!report.privateOnly) {
        data.status = status.selectedIndex;
        data.officialResponse = note.value;
      }
      if (kind === 'hide') {
        data.hidden = 1;
        const label = element('label', report.privateOnly ? 'Outcome for the author' : 'Reason for keeping private');
        reason.required = true;
        reason.add(new Option('Choose a reason', ''));
        for (const [code, text] of choices) reason.add(new Option(text, code));
        reason.value = report.reason || '';
        label.append(reason);
        form.append(label, element('p', 'Only the author and moderators see the reason. This clears flags and closes any second review.'));
      } else if (kind === 'publish') {
        data.hidden = 0;
        form.append(element('p', 'Anyone can read the full report, see its photo and copy the response. This clears flags and closes any second review.'),
          element('p', report.body, 'story'));
        const label = element('label', '', 'tick');
        const check = element('input');
        check.type = 'checkbox';
        check.required = true;
        label.append(check, 'I checked the report and response for identifying details.');
        form.append(label);
      } else form.append(element('p', 'Visibility stays unchanged. A published report’s response is public. Flags and second reviews stay open.'));
      if (!report.privateOnly) form.append(element('p', 'Status · ' + statuses[data.status], 'hint'));
      if (note.value.trim()) form.append(element('p', 'Official response · ' + note.value, 'story'));
      else if (report.officialResponse) form.append(element('p', 'The existing response will be removed.'));
    }
    const actions = element('div', '', 'row');
    const submit = element('button', labels[kind], kind === 'ban' ? 'danger' : 'primary');
    actions.append(button('Cancel', () => dialog.close()), submit);
    form.append(actions);
    form.onsubmit = event => {
      event.preventDefault();
      if (kind === 'hide') data.reason = reason.value;
      dialog.close();
      onSave(report, data, kind);
    };
    dialog.replaceChildren(form);
    dialog.showModal();
  }
}
