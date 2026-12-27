import assert from 'node:assert/strict';
import test from 'node:test';
import Fastify from 'fastify';
import { adminAccess } from './admin-access.js';

test('desk sessions expire at a fixed deadline, cannot renew and can be revoked separately', async t => {
  let now = 1000;
  const desk = adminAccess('example-key', () => now);
  const app = Fastify();
  desk.register(app);
  t.after(() => app.close());
  const open = headers => app.inject({ method: 'POST', url: '/admin/session', headers });
  const issue = async () => {
    const response = await open({ 'x-admin-key': 'example-key' });
    assert.equal(response.statusCode, 200);
    const { token, lifetime } = response.json();
    assert.equal(lifetime, 30 * 60_000);
    return { headers: { 'x-admin-session': token } };
  };

  const a = await issue();
  const b = await issue();
  assert.notDeepEqual(a, b);
  assert.equal(desk.authorized(a), true);
  assert.equal((await open(a.headers)).statusCode, 403);
  assert.equal((await app.inject({ method: 'DELETE', url: '/admin/session', headers: a.headers })).statusCode, 204);
  assert.equal(desk.authorized(a), false);
  now += 30 * 60_000 - 1;
  assert.equal(desk.authorized(b), true);
  now++;
  assert.equal(desk.authorized(b), false);
});

test('no session can be issued when the admin key is disabled', async t => {
  const desk = adminAccess('');
  const app = Fastify();
  desk.register(app);
  t.after(() => app.close());
  assert.equal((await app.inject({ method: 'POST', url: '/admin/session' })).statusCode, 403);
  assert.equal(desk.authorized({ headers: {} }), false);
});
