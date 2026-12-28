import { checkLeads } from './lead-tests.js';
import sharp from 'sharp';
import { build as createServer } from './server.js';
import pg from 'pg';
import { randomUUID } from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import assert from 'node:assert/strict';

// Each PostgreSQL test instance gets a new local database, never the configured service.
async function build(options) {
  if (!process.env.TEST_PG_PORT || !options.DB_FILE) return createServer(options);
  const url = new URL('postgres://tester@127.0.0.1/postgres');
  url.port = process.env.TEST_PG_PORT;
  const client = new pg.Client({ connectionString: url.href });
  await client.connect();
  const name = 'test_' + randomUUID().replaceAll('-', '');
  await client.query('CREATE DATABASE ' + name);
  url.pathname = '/' + name;
  const server = await createServer({ ...options, DATABASE_URL: url.href, NODE_ENV:'test' });
  server.addHook('onClose', async () => {
    await client.query('DROP DATABASE ' + name + ' WITH (FORCE)');
    await client.end();
  });
  return server;
}

await assert.rejects(build({ REQUIRE_CLOUD:'1' }), /required/);
await assert.rejects(build({ APK_VERSION_CODE:'3', APK_RELEASE_TAG:'https://example.com' }), /APK_RELEASE_TAG/);
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'jn-'));
const app = await build({ REVIEW_FIRST: '0', DB_FILE: `${dir}/t.db`, UPLOAD_DIR: `${dir}/up`, JWT_SECRET: 'x', ADMIN_KEY: 'adm', FLAG_THRESHOLD: '3', FLAG_MIN_AGE_HOURS: '0', REPORTS_PER_HOUR: '5', SIGNUPS_PER_HOUR: '100' });
await app.listen({ port: 0 });
const base = `http://127.0.0.1:${app.server.address().port}`;
const j = async (m, p, b, t, extra = {}) => {
  const r = await fetch(base + p, { method: m, headers: { 'content-type': 'application/json', ...(t ? { authorization: `Bearer ${t}` } : {}), ...extra }, body: b ? JSON.stringify(b) : undefined });
  return { s: r.status, d: r.status === 204 ? null : await r.json().catch(() => null) };
};
const ok = (n) => console.log('ok  ', n);

const a = (await j('POST', '/v1/auth/anonymous')).d, b = (await j('POST', '/v1/auth/anonymous')).d;
assert.ok(a.accessToken && a.alias && a.userId !== b.userId); ok('anonymous accounts');

const refresh = (t) => j('POST', '/v1/auth/refresh', { refreshToken: t });
const r0 = a.refreshToken, r1 = (await refresh(r0)).d.refreshToken;
const retry = await refresh(r0); assert.equal(retry.s, 200); ok('lost refresh response can be retried');
assert.equal((await refresh(r1)).s, 401);
const r3 = await refresh(retry.d.refreshToken); assert.equal(r3.s, 200);
assert.equal((await refresh(r0)).s, 401); a.accessToken = r3.d.accessToken; ok('old refresh tokens die');

assert.equal((await j('GET', '/v1/reports')).s, 401); ok('auth required');
assert.equal((await j('POST', '/v1/reports', { city: 'Delhi', category: 'Police', whenText: 'Today', body: 'short' }, a.accessToken)).s, 400); ok('validation');

const body = 'Traffic constable asked for 500 rupees at the roundabout. Badge 4782.';
const c = await j('POST', '/v1/reports', { city: 'Delhi', category: 'Police', whenText: 'Today', body, office: 'CP post', amount: '500' }, a.accessToken);
assert.equal(c.d.createdAt % 86400000, 0);
assert.equal(c.s, 201); assert.equal(c.d.mine, true); assert.equal(c.d.title, 'Traffic constable asked for 500 rupees at the roundabout'); ok('create report');

const list = (await j('GET', '/v1/reports?city=Delhi', null, b.accessToken)).d;
assert.equal(list.items.length, 1); assert.equal(list.items[0].mine, false); ok('feed + filter');
assert.equal((await j('GET', '/v1/reports?q=constable', null, b.accessToken)).d.items.length, 1); ok('search');

const id = c.d.id;
assert.equal((await j('POST', `/v1/reports/${id}/confirm`, null, a.accessToken)).s, 403); ok('cannot confirm own');
await j('POST', `/v1/reports/${id}/confirm`, null, b.accessToken);
const again = await j('POST', `/v1/reports/${id}/confirm`, null, b.accessToken);
assert.equal(again.d.confirmations, 1); ok('confirm is once per person');

assert.equal((await j('POST', `/v1/reports/${id}/comments`, { text: 'Same here' }, b.accessToken)).s, 201);
const comments = (await j('GET', `/v1/reports/${id}/comments`, null, a.accessToken)).d;
assert.equal(comments.length, 1);
assert.equal(comments[0].createdAt % 86400000, 0);
ok('public reports and comments omit precise timestamps');
const al = (await j('GET', '/v1/alerts', null, a.accessToken)).d.map((x) => x.text);
assert.ok(al.some((t) => t.includes('commented'))); ok('author gets alert');

assert.equal((await j('POST', `/admin/reports/${id}`, { status: 2 }, null, { 'x-admin-key': 'nope' })).s, 403);
await j('POST', `/admin/reports/${id}`, { status: 2, officialResponse: 'Notice served.' }, null, { 'x-admin-key': 'adm' });
const one = (await j('GET', `/v1/reports/${id}`, null, a.accessToken)).d;
assert.equal(one.status, 2); assert.equal(one.officialResponse, 'Notice served.'); ok('admin status + response');

const jpeg = await sharp({ create: { width: 8, height: 8, channels: 3, background: 'white' } })
  .withMetadata().jpeg().toBuffer();
const fd = new FormData(); fd.append('file', new Blob([jpeg], { type: 'image/jpeg' }), 'a.jpg');
const up = await fetch(base + '/v1/media', { method: 'POST', headers: { authorization: `Bearer ${a.accessToken}` }, body: fd });
const m = await up.json(); assert.equal(up.status, 201); assert.equal(m.sha256.length, 64);
assert.equal((await fetch(base + '/media/' + m.mediaId + '.jpg')).status, 404);
const c2 = await j('POST', '/v1/reports', { city: 'Mumbai', category: 'Traffic', whenText: 'Just now', body: 'Toll booth takes double and gives no receipt at all.', mediaId: m.mediaId, evidenceHash: m.sha256 }, a.accessToken);
const reader = async report => (await j('POST', '/v1/reports/' + report + '/comments', { text: 'Another comment' }, b.accessToken)).d.alias;
const thread = await reader(id);
assert.match(thread, /^Reader [a-f0-9]{8}$/);
assert.equal(thread, await reader(id));
assert.notEqual(thread, await reader(c2.d.id));
assert.ok(!al.join(' ').includes(b.alias));
ok('comments use a separate name per discussion and alerts omit account aliases');
assert.ok(c2.d.photoUrl); assert.equal((await fetch(base + c2.d.photoUrl)).status, 200); ok('media upload + fetch');
const saved = Buffer.from(await (await fetch(base + c2.d.photoUrl)).arrayBuffer());
assert.equal((await sharp(saved).metadata()).exif, undefined);
assert.equal(c2.d.evidenceHash, m.sha256);
const bad = new FormData(); bad.append('file', new Blob(['hello'], { type: 'text/plain' }), 'a.txt');
assert.equal((await fetch(base + '/v1/media', { method: 'POST', headers: { authorization: `Bearer ${a.accessToken}` }, body: bad })).status, 415); ok('rejects non-images');

const users = [a]; for (let i = 0; i < 3; i++) users.push((await j('POST', '/v1/auth/anonymous')).d);
for (const u of users.slice(1)) await j('POST', `/v1/reports/${c2.d.id}/flag`, null, u.accessToken);
assert.equal((await j('GET', `/v1/reports/${c2.d.id}`, null, b.accessToken)).s, 404); ok('3 flags hide a report');
assert.ok((await j('GET', '/admin/queue', null, null, { 'x-admin-key': 'adm' })).d.some((r) => r.id === c2.d.id)); ok('moderation queue');

const st = (await j('GET', '/v1/stats', null, b.accessToken)).d; assert.equal(st.total, 1); ok('stats');
assert.equal((await j('DELETE', '/v1/me/reports', null, b.accessToken)).s, 204); ok('delete my reports');
assert.equal((await j('DELETE', '/v1/me', null, a.accessToken)).s, 204);
assert.equal((await j('GET', '/v1/reports', null, a.accessToken)).s, 401);
assert.equal((await j('GET', '/v1/reports', null, b.accessToken)).d.items.length, 0); ok('delete account removes everything');
const user = async () => (await j('POST', '/v1/auth/anonymous')).d;
const post = (u, extra = {}) => j('POST', '/v1/reports', { city: 'Delhi', category: 'Police', whenText: 'Today', body: 'A long enough report body for this test case.', ...extra }, u.accessToken);
const p1 = await user(), p2 = await user();
for (let i = 0; i < 5; i++) assert.equal((await post(p1)).s, 201);
assert.equal((await post(p1)).s, 429); assert.equal((await post(p2)).s, 201); ok('limits are per person, not per network');

const first = (await j('GET', '/v1/reports?limit=4', null, p2.accessToken)).d;
const rest = (await j('GET', `/v1/reports?limit=20&before=${first.nextCursor}`, null, p2.accessToken)).d;
assert.equal(new Set([...first.items, ...rest.items].map((x) => x.id)).size, 6); ok('pages skip nothing');
assert.equal((await j('GET', '/v1/reports?city=Delhi&city=Mumbai', null, p2.accessToken)).s, 200); ok('odd query strings are safe');

const upload = async (u) => { const f = new FormData(); f.append('file', new Blob([jpeg], { type: 'image/jpeg' }), 'x.jpg');
  return (await fetch(base + '/v1/media', { method: 'POST', headers: { authorization: `Bearer ${u.accessToken}` }, body: f })).json(); };
// This server publishes ordinary reports immediately. A restricted one must stay hidden throughout.
{
  const owner = await user(), photo = await upload(owner);
  const team = { 'x-admin-key': 'adm' };
  const draft = { city: 'Delhi', category: 'Police', whenText: 'Today', body: 'Fictional yellow lighthouse for testing.',
    requestId: randomUUID(), mediaId: photo.mediaId, freshAlias: false, commentsOpen: true };
  const send = () => j('POST', '/v1/private-reports', draft, owner.accessToken);
  assert.equal((await j('GET', '/v1/places')).d.privateReports, true);
  const first = await send();
  assert.equal(first.s, 201);
  const { id, photoUrl, commentsOpen } = first.d;
  assert.equal(commentsOpen, false);
  assert.equal((await send()).d.id, id);
  assert.equal((await post(owner, draft)).s, 409);
  assert.equal((await post(owner, { privateOnly: true })).s, 400);
  assert.equal((await post(owner, { mediaId: photo.mediaId })).s, 400);
  const adminPath = '/admin/reports/' + id;
  const ownPath = '/v1/me/reports/' + id;
  const update = changes => j('POST', adminPath, changes, null, team);
  const read = async () => (await j('GET', '/v1/me/reports', null, owner.accessToken)).d[0];
  const pending = await read();
  assert.equal(pending.privateOnly, true);
  assert.equal(pending.hidden, 1);
  assert.equal((await j('GET', '/admin/queue?show=restricted', null, null, team)).d[0].privateOnly, true);
  assert.equal((await fetch(base + photoUrl, { headers: team })).status, 200);
  const closed = { hidden: 1, reason: 'recorded', revision: pending.revision };
  for (const bad of [{ hidden: 0 }, { status: 1 }, { officialResponse: 'Test' }, { reason: null }])
    assert.equal((await update({ ...closed, ...bad })).s, 400);
  assert.equal((await update(closed)).s, 200);
  assert.equal((await update(closed)).s, 409);
  const history = await read();
  assert.equal(history.reason, 'recorded');
  assert.equal(history.hidden, 1);
  assert.equal((await j('POST', ownPath + '/appeal', { revision: history.revision }, owner.accessToken)).s, 409);
  assert.equal((await j('GET', '/v1/reports?q=lighthouse', null, b.accessToken)).d.items.length, 0);
  assert.equal((await j('GET', '/v1/stats', null, b.accessToken)).d.total, 6);
  for (const [method, suffix] of [['GET',''], ['GET','/comments'], ['POST','/confirm'], ['POST','/flag']])
    assert.equal((await j(method, '/v1/reports/' + id + suffix, null, b.accessToken)).s, 404);
  assert.equal((await fetch(base + photoUrl)).status, 404);
  assert.equal((await j('DELETE', ownPath, null, owner.accessToken)).s, 204);
  assert.equal((await fetch(base + photoUrl, { headers: team })).status, 404);
  ok('reviewers-only reports and photos stay private through retries, moderation and withdrawal');
}
const p3 = await user(), ph = await upload(p3), withPhoto = (await post(p3, { mediaId: ph.mediaId })).d;
await j('POST', `/admin/reports/${withPhoto.id}`, { hidden: 1 }, null, { 'x-admin-key': 'adm' });
assert.equal((await fetch(base + withPhoto.photoUrl)).status, 404);
assert.equal((await fetch(base + withPhoto.photoUrl, { headers: { 'x-admin-key': 'adm' } })).status, 200);
const adminLogin = await app.inject({ method:'POST', url:'/admin/session', headers:{'x-admin-key':'adm'} });
assert.equal(adminLogin.statusCode, 200);
assert.equal(adminLogin.headers['cache-control'], 'no-store');
assert.equal(adminLogin.headers['set-cookie'], undefined);
const deskHeaders = { 'x-admin-session': adminLogin.json().token };
const photoAccess = () => fetch(base + withPhoto.photoUrl, { headers:deskHeaders });
assert.equal((await photoAccess()).status, 200);
assert.equal((await app.inject({method:'DELETE',url:'/admin/session',headers:deskHeaders})).statusCode, 204);
assert.equal((await photoAccess()).status, 404);
ok('a locked desk loses access to private evidence');
assert.equal((await j('GET', `/v1/reports/${withPhoto.id}/comments`, null, p2.accessToken)).s, 404); ok('taken-down content is not served');

await j('POST', `/admin/reports/${withPhoto.id}`, { hidden: 0 }, null, { 'x-admin-key': 'adm' });
for (let i = 0; i < 4; i++) await j('POST', `/v1/reports/${withPhoto.id}/flag`, null, (await user()).accessToken);
assert.equal((await j('GET', `/v1/reports/${withPhoto.id}`, null, p2.accessToken)).s, 200); ok('reviewed reports are not auto-hidden');

const withdrawal = '/v1/me/reports/' + withPhoto.id;
assert.equal((await j('DELETE', withdrawal, null, p2.accessToken)).s, 404);
assert.equal((await j('DELETE', withdrawal, null, p3.accessToken)).s, 204);
assert.equal((await j('DELETE', withdrawal, null, p3.accessToken)).s, 404);
ok('owners alone can withdraw a report');
assert.equal((await fetch(base + withPhoto.photoUrl)).status, 404); ok('deleting reports deletes photos');

await j('POST', `/admin/users/${p2.userId}/ban`, null, null, { 'x-admin-key': 'adm' });
assert.equal((await j('GET', '/v1/reports', null, p2.accessToken)).s, 403);
assert.equal((await refresh(p2.refreshToken)).s, 403); ok('banned users get 403, not a fresh account');
const page = await fetch(base + '/admin'); assert.equal(page.status, 200); assert.match(await page.text(), /Moderation/); ok('moderator page loads');
await assert.rejects(build({ NODE_ENV: 'production', JWT_SECRET: 'x' })); ok('weak secrets refused in production');
const q = await build({ DB_FILE: `${dir}/r.db`, UPLOAD_DIR: `${dir}/up2`, SIGNUPS_PER_HOUR: '3' });
const codes = [];
for (let i = 0; i < 4; i++) codes.push((await q.inject({ method: 'POST', url: '/v1/auth/anonymous', headers: { authorization: `Bearer fake${i}` } })).statusCode);
assert.deepEqual(codes, [201, 201, 201, 429]); ok('sign-up limit cannot be dodged with fake headers');
await q.close();

async function checkDesk() {
  const desk = await build({ DB_FILE: dir + '/desk.db', UPLOAD_DIR: dir + '/desk', ADMIN_KEY: randomUUID() });
  const page = await desk.inject('/admin');
  assert.match(page.headers['content-security-policy'], /manifest-src 'self'/);
  assert.equal(page.headers['cache-control'], 'no-store');
  const manifest = (await desk.inject('/admin/manifest.webmanifest')).json();
  assert.equal(manifest.start_url, '/admin');
  assert.equal(manifest.scope, '/admin');
  assert.equal(manifest.display, 'standalone');
  for (const {src, sizes} of manifest.icons) {
    const icon = await desk.inject(src);
    assert.equal(icon.headers['content-type'], 'image/png');
    const {width, height} = await sharp(icon.rawPayload).metadata();
    assert.equal(width + 'x' + height, sizes);
  }
  for (const file of ['style.css','panel.js','session.js','review.js','icon.svg','desk.svg']) {
    assert.equal((await desk.inject('/admin/'+file)).statusCode, 200);
  }
  for (let i = 0; i < 11; i++) {
    const r = await desk.inject({ method:'POST', url:'/admin/session' });
    assert.equal(r.statusCode, i < 10 ? 403 : 429);
  }
  await desk.close();
}
await checkDesk();
ok('installable desk assets, no-store and sign-in rate limit');

const held = await build({ DB_FILE: dir + '/held.db', UPLOAD_DIR: dir + '/held', ADMIN_KEY: 'admin' });
const createUser = async () => (await held.inject({ method:'POST', url:'/v1/auth/anonymous' })).json();
const alice = await createUser(), bob = await createUser();
const asUser = u => ({ authorization: 'Bearer ' + u.accessToken });
const team = { 'x-admin-key': 'admin' };
const requestId = crypto.randomUUID();
const pending = await held.inject({ method:'POST', url:'/v1/reports', headers:asUser(alice),
  payload: { city:'Delhi', category:'Police', whenText:'Today', body, requestId, freshAlias:true } });
assert.equal(pending.statusCode, 201);
const replay = await held.inject({ method:'POST', url:'/v1/reports', headers:asUser(alice),
  payload: { city:'Delhi', category:'Police', whenText:'Today', body, requestId, freshAlias:true } });
assert.equal(replay.json().id, pending.json().id);
assert.equal(replay.statusCode, 200);
const parallelId = randomUUID();
const concurrent = await Promise.all([1,2].map(() => held.inject({
  method:'POST', url:'/v1/reports', headers:asUser(alice),
  payload:{ city:'Delhi', category:'Traffic', whenText:'Today', body, requestId:parallelId }
})));
assert.deepEqual(concurrent.map(r => r.statusCode).sort(), [200,201]);
assert.equal(concurrent[0].json().id,concurrent[1].json().id);
const hide = await held.inject({ method:'POST',url:'/admin/reports/2',headers:team,payload:{hidden:1} });
assert.equal(hide.statusCode,200);

for (const url of ['/v1/reports/1','/v1/reports/1/comments']) {
  assert.equal((await held.inject({ url, headers:asUser(bob) })).statusCode, 404);
}
assert.equal((await held.inject({ url:'/v1/stats', headers:asUser(bob) })).json().total, 0);
const queue = async (show='todo') => (await held.inject({ url:'/admin/queue?show='+show, headers:team })).json();
const history = async who => (await held.inject({url:'/v1/me/reports',headers:asUser(who)})).json();
assert.deepEqual(await history(bob), []);
assert.deepEqual((await history(alice))[1], {id:1, city:'Delhi',category:'Police',hidden:1,reviewed:0,status:0,revision:0,reason:null,appeal:0});
assert.equal((await history(alice))[0].reviewed, 1);
assert.equal((await held.inject({url:'/v1/me/reports'})).statusCode, 401);
assert.deepEqual((await queue('all&id=2')).map(r => r.id), [2]);
assert.equal((await held.inject({url:'/admin/queue?id=-5',headers:team})).statusCode, 400);
ok('report history is private, metadata-only and includes review state');
assert.equal((await held.inject({url:'/admin/counts'})).statusCode, 403);
const counts = async () => (await held.inject({url:'/admin/counts',headers:team})).json();
assert.deepEqual(await counts(), {todo:1, flagged:0, appeals:0, published:0});
const [row] = await queue();
assert.equal(row.hidden, 1);
for (const field of ['userId','alias','createdAt']) assert.ok(!(field in row));
const change = payload => held.inject({ method:'POST', url:'/admin/reports/1', headers:team, payload });
assert.equal((await change({ status:8, hidden:0 })).statusCode, 400);
assert.equal((await change({ officialResponse:'Review pending' })).statusCode, 200);
assert.equal((await queue()).length, 1);
assert.equal((await change({ hidden:0, revision:row.revision })).statusCode, 409);
assert.equal((await change({ status:1, hidden:0 })).statusCode, 200);
assert.equal((await queue()).length, 0);
assert.equal((await queue('visible')).length, 1);
assert.deepEqual(await counts(), {todo:0, flagged:0, appeals:0, published:1});
const appeal = (user,revision,extra={}) => held.inject({method:'POST',url:'/v1/me/reports/1/appeal',
  headers:asUser(user),payload:{revision,...extra}});
const current = async () => (await history(alice)).find(item => item.id === 1);
const visible = await current();
assert.equal((await appeal(alice,visible.revision)).statusCode,409);
assert.equal((await change({hidden:1,revision:visible.revision,reason:'arbitrary text'})).statusCode,400);
assert.equal((await change({hidden:0,revision:visible.revision,reason:'scope'})).statusCode,400);
assert.equal((await change({hidden:1,revision:visible.revision,reason:'privacy'})).statusCode,200);
const decision = await current();
assert.equal(decision.reason,'privacy');
assert.equal((await appeal(bob,decision.revision)).statusCode,409);
assert.equal((await appeal(alice,visible.revision)).statusCode,409);
assert.equal((await appeal(alice,decision.revision,{note:'extra'})).statusCode,400);
const retries = await Promise.all([appeal(alice,decision.revision),appeal(alice,decision.revision)]);
assert.deepEqual(retries.map(r => r.statusCode).sort(),[204,409]);
assert.equal((await counts()).todo,1);
assert.equal((await counts()).appeals,1);
assert.equal((await queue('appeals')).length,1);
const appealed = await current();
assert.equal(appealed.hidden,1);
assert.equal(appealed.appeal,1);
assert.equal((await change({hidden:0,revision:decision.revision})).statusCode,409);
assert.equal((await change({hidden:1,revision:appealed.revision})).statusCode,400);
assert.equal((await change({hidden:1,revision:appealed.revision,reason:'safety'})).statusCode,200);
assert.equal((await counts()).todo,0);
assert.equal((await current()).appeal,2);
assert.equal((await appeal(alice,(await current()).revision)).statusCode,409);
assert.equal((await change({hidden:0,revision:(await current()).revision})).statusCode,200);
assert.equal((await current()).reason,null);
const published = (await held.inject({url:'/v1/reports/1',headers:asUser(bob)})).json();
assert.equal(published.id,1);
for (const field of ['appeal','reason','review_reason','revision']) assert.ok(!(field in published));
ok('private decisions, one second review, concurrency, stale edits and public field separation');
const login = await held.inject({method:'POST',url:'/admin/session',headers:team});
const reviewer = { 'x-admin-session':login.json().token };
const sessionPost = (url, payload) => held.inject({method:'POST',url,headers:reviewer,payload});
const visibleRevision = (await current()).revision;
assert.equal((await held.inject({url:'/admin/queue', headers:reviewer})).statusCode, 200);
assert.equal((await sessionPost('/admin/reports/1', {hidden:1})).statusCode, 409);
assert.equal((await sessionPost('/admin/reports/1', {revision:visibleRevision,hidden:1})).statusCode, 400);
assert.equal((await sessionPost('/admin/users/1/ban', {})).statusCode, 403);
assert.equal((await sessionPost('/admin/reports/1/ban', {revision:visibleRevision-1})).statusCode, 409);
assert.equal((await queue('visible')).length, 1);
assert.equal((await sessionPost('/admin/reports/1/ban', {revision:visibleRevision})).statusCode, 200);
ok('desk decisions and account bans require the current revision');
assert.equal((await change({ hidden:0 })).statusCode,409);
assert.equal((await queue('visible')).length,0);
await held.close();
const cloudKey = crypto.randomUUID();
const cloud = await build({ REPORTS_PER_HOUR:'20', APK_VERSION_CODE:"3", APK_RELEASE_TAG:"v0.4.0", DB_FILE: ':memory:', UPLOAD_DIR: dir + '/test-host',
  RENDER_TEST:'1', REVIEW_FIRST:'0', NODE_ENV:'production',
  ADMIN_KEY:cloudKey, JWT_SECRET:crypto.randomUUID() });
assert.deepEqual((await cloud.inject('/health')).json(), { ok:true, service:'jannetra-test' });
assert.deepEqual((await cloud.inject('/v1/release')).json(), { versionCode:3, tag:'v0.4.0' });
assert.equal((await cloud.inject('/admin/health')).statusCode,403);
assert.match((await cloud.inject('/admin')).body, /Temporary test server/);
assert.equal((await cloud.inject('/admin/queue')).statusCode, 403);
const tester = (await cloud.inject({method:'POST',url:'/v1/auth/anonymous'})).json();
const submission = await cloud.inject({method:'POST',url:'/v1/reports',headers:asUser(tester),
  payload:{city:'Delhi',category:'Police',whenText:'Today',body}});
assert.equal(submission.statusCode,201);
assert.deepEqual((await cloud.inject({url:'/v1/reports',headers:asUser(tester)})).json().items,[]);
const setup = (await cloud.inject({url:'/admin/health',headers:{'x-admin-key':cloudKey}})).json().deployment;
assert.deepEqual(setup,{testHost:true,reviewFirst:true,cloudRequired:false,hostedDatabase:Boolean(process.env.TEST_PG_PORT),
  hostedPhotos:false,updateTag:'v0.4.0'});
const cloudReview = payload => cloud.inject({method:'POST',url:'/admin/reports/1',
  headers:{'x-admin-key':cloudKey},payload});
assert.equal((await cloudReview({hidden:0})).statusCode,409);
assert.equal((await cloudReview({revision:0,hidden:1})).statusCode,400);
assert.equal((await cloudReview({revision:0,hidden:1,reason:'scope'})).statusCode,200);
assert.equal((await cloud.inject({url:'/v1/reports',headers:asUser(tester)})).json().items.length,0);
ok('hosted review requires a current revision and a private reason when hiding');
const catalog = (await cloud.inject('/v1/places')).json();
assert.equal(new Set(catalog.regions).size,249);
assert.ok(catalog.regions.includes('France (FR)') && catalog.regions.includes('India (IN)'));
assert.ok(catalog.currencies.includes('USD') && catalog.currencies.includes('EUR'));
const globalPost = (city, amount) => cloud.inject({method:'POST', url:'/v1/reports',headers:asUser(tester),
  payload:{city,amount,body:'Synthetic office requested a fee for a form.',category:'Other',whenText:'Today'}});
const intl = await globalPost('France (FR)','EUR 250');
assert.equal(intl.statusCode,201);
assert.equal(intl.json().reportedAmount,'EUR 250');
assert.equal(intl.json().amount,null);
const intlId = intl.json().id;
assert.equal((await cloud.inject({url:'/v1/reports/'+intlId,headers:asUser(tester)})).statusCode,404);
const queueRow = (await cloud.inject({url:'/admin/queue?show=todo',headers:{'x-admin-key':cloudKey}})).json()[0];
assert.equal(queueRow.amount,'EUR 250');
assert.equal(queueRow.city,'France (FR)');
assert.equal((await cloud.inject({method:'POST',url:'/admin/reports/'+intlId,headers:{'x-admin-key':cloudKey},
  payload:{hidden:0,revision:queueRow.revision}})).statusCode,200);
const world = (await cloud.inject({url:'/v1/reports?city=France%20%28FR%29', headers:asUser(tester)})).json();
assert.equal(world.items.length,1);
assert.equal(world.items[0].amount,null);
assert.equal(world.items[0].reportedAmount,'EUR 250');
assert.equal((await cloud.inject({url:'/v1/stats',headers:asUser(tester)})).json().cities[0].name,'France (FR)');
ok('country-level reporting, approval, feed and legacy currency separation');
for (const [city,amount] of [['France (FR)','250'],['France (FR)','XYZ 250'],['France (FR)','EUR 12.50'],
  ['France (FR)','EUR 1234567890'],['Example street 123 (FR)','EUR 2'],['Mumbai','USD 250']]) {
  assert.equal((await globalPost(city,amount)).statusCode,400);
}
const legacyMoney = await globalPost('Mumbai','750');
assert.equal(legacyMoney.json().reportedAmount,null);
assert.equal(legacyMoney.json().amount,'750');
assert.equal((await globalPost('Brazil (BR)',null)).statusCode,201);
const noLocation = await cloud.inject({method:'POST',url:'/v1/reports',headers:asUser(tester),
  payload:{city:'Other city',amount:'JPY 100',category:'Procurement',whenText:'Earlier',body}});
assert.equal(noLocation.statusCode,201);
assert.equal(noLocation.json().reportedAmount,'JPY 100');
assert.equal(noLocation.json().amount,null);
assert.ok(catalog.categories.includes('Procurement') && catalog.whenOptions.includes('Earlier'));
ok('allowlisted area and currency, whole units and Indian report compatibility');
await cloud.close();
ok('cloud test health, moderation gate and private defaults');
ok('review-first visibility, minimized queue, validation and ban');

assert.equal((await app.inject({ method: 'POST', url: '/v1/agent-leads', payload: {} })).statusCode, 404);
await checkLeads(build, dir);
ok('opt-in lead inbox, agent isolation, private transitions, data removal, validation and rate limits');
await app.close(); console.log('\nall server tests passed');
