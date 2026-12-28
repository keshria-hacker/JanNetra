import assert from 'node:assert/strict';
import { createHash, randomBytes, randomUUID } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { configureAgents } from './leads.js';

export async function checkLeads(build, dir) {
  const agentKey = randomBytes(32).toString('hex');
  const digest = createHash('sha256').update(agentKey).digest('hex');
  const config = { name: 'civic-demo', digest, hosts: ['example.org'] };
  const settings = (...list) => ({ AGENT_SOURCES: JSON.stringify(list) });
  assert.throws(() => configureAgents(settings(config, config)));
  assert.throws(() => configureAgents(settings({ ...config, hosts: ['*.org'] })));
  assert.throws(() => configureAgents({ ...settings(config), ADMIN_KEY: agentKey }));
  const app = await build({ ...settings(config), ADMIN_KEY: 'adm', DB_FILE: dir + '/lead.db', UPLOAD_DIR: dir + '/lead' });
  const origin = await app.listen({ host: '127.0.0.1', port: 0 });
  const agent = { 'x-agent-key': agentKey }, team = { 'x-admin-key': 'adm' };
  const example = 'examples/fictional-lead.json';
  const sample = JSON.parse(readFileSync(example));
  const send = (payload, headers = agent) => app.inject({ method: 'POST', url: '/v1/agent-leads', headers, payload });
  const list = async stage => (await app.inject({ url: '/admin/leads?stage=' + stage, headers: team })).json();
  try {
    assert.equal((await send(sample, team)).statusCode, 403);
    assert.equal((await app.inject({ url: '/admin/leads', headers: agent })).statusCode, 403);
    assert.equal((await app.inject({ url: '/admin/queue', headers: agent })).statusCode, 403);
    assert.equal((await app.inject({ url: '/v1/reports', headers: agent })).statusCode, 401);
    const run = (...args) => promisify(execFile)(process.execPath, ['examples/submit-lead.mjs', example, ...args], {
      env: { JANNETRA_AGENT_KEY: agentKey, JANNETRA_ORIGIN: origin },
    });
    assert.match((await run()).stdout, /No data sent/);
    assert.equal((await list('new')).items.length, 0);
    const { stdout } = await run('--send');
    const replay = await send(sample);
    assert.equal(replay.statusCode, 200);
    const { receipt } = replay.json();
    assert.ok(stdout.includes(receipt) && !stdout.includes(agentKey));
    assert.equal((await send({ ...sample, locator: 'Page 4' })).statusCode, 409);
    const queue = await list('new');
    assert.equal(queue.items.length, 1);
    assert.deepEqual(queue.items[0].lead, sample);
    assert.deepEqual((await app.inject({ url: '/admin/queue', headers: team })).json(), []);
    const review = payload => app.inject({ method: 'POST', url: '/admin/leads/' + receipt, headers: team, payload });
    assert.equal((await review({ revision: 0, stage: 'closed', outcome: 'documented' })).statusCode, 409);
    assert.equal((await review({ revision: 0, stage: 'checking', hidden: 0 })).statusCode, 400);
    assert.equal((await review({ revision: 0, stage: 'checking' })).statusCode, 200);
    assert.equal((await review({ revision: 0, stage: 'checking' })).statusCode, 409);
    assert.equal((await review({ revision: 1, stage: 'closed', outcome: 'published' })).statusCode, 400);
    assert.equal((await review({ revision: 1, stage: 'closed', outcome: 'unsafe' })).statusCode, 200);
    const closed = await list('closed');
    assert.equal(closed.items[0].lead, null);
    assert.deepEqual(closed.counts, { new: 0, checking: 0, closed: 1 });
    for (const change of [
      { sourceUrl: 'https://example.org.invalid/page' }, { sourceUrl: 'https://example.org/page?id=1' },
      { sourceUrl: 'https://person@example.org/private' }, { observation: 'An email address: example@example.org' },
      { sourceDate: '2025-02-30' }, { uncertainty: '' }, { hidden: 0 },
    ]) assert.equal((await send({ ...sample, requestId: randomUUID(), ...change })).statusCode, 400);
    assert.equal((await send(sample)).statusCode, 429);
  } finally { await app.close(); }
}
