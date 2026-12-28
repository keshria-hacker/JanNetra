import { purgeLeads } from './leads.js';
import test from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID, createHash } from 'node:crypto';
import { mkdtempSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import pg from 'pg';
import { monitor } from './monitor.js';
import { openStore } from './store.js';
import { photoStore } from './photos.js';
import { importSnapshot } from './import-snapshot.js';

const config = { SUPABASE_URL: 'https://example.supabase.co', SUPABASE_SERVICE_ROLE_KEY: randomUUID(), DATABASE_URL:'configured' };
function fakeStorage() {
  const files = new Map();
  return photoStore(config, async (url, options) => {
    assert.equal(options.redirect, 'error');
    assert.equal(options.headers.apikey, config.SUPABASE_SERVICE_ROLE_KEY);
    const path = new URL(url).pathname;
    const name = path.split('/').at(-1);
    if (path === '/storage/v1/bucket/jannetra') return Response.json({ id:'jannetra', public:false });
    if (options.method === 'POST') {
      assert.match(path, /^\/storage\/v1\/object\/jannetra\//);
      if (files.has(name)) return Response.json({}, {status:409});
      files.set(name, options.body);
      return Response.json({});
    }
    if (options.method === 'DELETE') {
      for (const key of JSON.parse(options.body).prefixes) files.delete(key);
      return Response.json([]);
    }
    assert.match(path, /^\/storage\/v1\/object\/authenticated\/jannetra\//);
    return files.has(name) ? new Response(files.get(name)) : Response.json({}, {status:404});
  });
}

test('private bucket, path validation and no cloud downgrade', async () => {
  const photos = fakeStorage();
  const name = randomUUID() + '.jpg';
  await photos.put(name, Buffer.from('synthetic'));
  assert.equal((await photos.get(name)).toString(), 'synthetic');
  await photos.remove(name);
  await assert.rejects(photos.get(name));
  await assert.rejects(photos.get('../outside'));
  await assert.rejects(photoStore(config, async () => Response.json({public:true,id:'jannetra'})).check());
  assert.throws(() => photoStore({ NODE_ENV:'production', DATABASE_URL:'configured' }));
});

test('health recovers on the next probe without restarting', async () => {
  let fail = true;
  const health = monitor({get: async () => { if (fail) throw new Error(); }}, fakeStorage());
  assert.equal((await health.check()).ok, false);
  fail = false;
  assert.equal((await health.check()).ok, true);
  await health.close();
});

test('automatic migration, recovery and SQLite snapshot import', { skip: !process.env.TEST_PG_PORT }, async t => {
  const base = new URL('postgres://tester@127.0.0.1/postgres');
  base.port = process.env.TEST_PG_PORT;
  const admin = new pg.Client({ connectionString: base.href });
  await admin.connect();
  const name = 'migration_' + randomUUID().replaceAll('-', '');
  await admin.query('CREATE DATABASE ' + name);
  t.after(async () => {
    await admin.query('DROP DATABASE ' + name + ' WITH (FORCE)');
    await admin.end();
  });
  base.pathname = '/' + name;
  const env = { DATABASE_URL: base.href };
  const dir = mkdtempSync(join(tmpdir(),'jn-import-'));
  const file = join(dir, 'snapshot.db');
  const source = await openStore({ DB_FILE:file });
  const srcPhotos = photoStore({UPLOAD_DIR:dir});
  const destPhotos = fakeStorage();
  const id = randomUUID();
  const bytes = Buffer.from('test picture');
  const hash = createHash('sha256').update(bytes).digest('hex');
  await source.run("INSERT INTO users(id,alias,created_at) VALUES('owner','example',0)");
  await source.run("INSERT INTO media VALUES(?,'owner',?,?,0)", id, id+'.jpg', hash);
  await source.run(`INSERT INTO reports(id,user_id,alias,city,category,when_text,title,body,created_at,media_id,hidden)
    VALUES(42,'owner','example','Delhi','Other','Today','title','sample',1,?,1)`,id);
  await source.run("UPDATE reports SET reviewed=1,appeal=1,review_reason='privacy' WHERE id=42");
  await source.run("INSERT INTO alerts(user_id,text,created_at) VALUES('owner','notice',0)");
  await source.run(`INSERT INTO reports(id,user_id,alias,city,category,when_text,title,body,created_at,private_only,hidden,comments_open)
    VALUES(41,'owner','demo','Delhi','Other','Today','title','sample',1,1,1,0)`);
  await source.run(`INSERT INTO agent_leads(id,agent,request_id,fingerprint,payload,created_at)
    VALUES(?,'demo',?,'hash','{}',?)`,randomUUID(),randomUUID(),Date.now());
  await source.close();
  let dest = await openStore(env);
  await assert.rejects(importSnapshot(file,srcPhotos,dest,destPhotos), /missing or damaged/);
  assert.equal((await dest.get('SELECT count(*) n FROM reports')).n,0);
  await srcPhotos.put(id+'.jpg',bytes);
  await destPhotos.put(id+'.jpg',bytes);
  const counts = await importSnapshot(file,srcPhotos,dest,destPhotos);
  assert.equal(counts.reports,2);
  assert.equal(counts.agent_leads,1);
  assert.equal(counts.alerts,1);
  await dest.close();
  dest = await openStore(env);
  t.after(() => dest.close());
  await assert.rejects(importSnapshot(file,srcPhotos,dest,destPhotos), /empty/);
  assert.equal((await dest.get('SELECT count(*) n FROM schema_migrations')).n,5);
  assert.equal((await dest.get("SELECT nextval('reports_id_seq') AS n")).n,43);
  assert.equal((await dest.get('SELECT private_only FROM reports WHERE id=41')).private_only,1);
  await assert.rejects(dest.run('UPDATE reports SET hidden=0 WHERE id=41'), /check constraint/);
  assert.equal((await dest.get('SELECT count(*) n FROM agent_leads')).n,1);
  await assert.rejects(dest.transaction(async () => {
    await dest.run('DELETE FROM reports');
    throw new Error('simulate interrupted write');
  }));
  await admin.query('SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname=$1', [name]);
  await new Promise(resolve => setTimeout(resolve, 300));
  assert.deepEqual(await dest.get('SELECT hidden,appeal,review_reason FROM reports WHERE id=42'),
    {hidden:1,appeal:1,review_reason:'privacy'});
  assert.deepEqual(await destPhotos.get(id+'.jpg'),bytes);
});

test('private constraints, expiry and cleanup leave current leads intact', async t => {
  const db = await openStore({ DB_FILE: ':memory:' });
  t.after(() => db.close());
  await db.run("INSERT INTO users(id,alias,created_at) VALUES('author','demo',0)");
  await db.run(`INSERT INTO reports(user_id,alias,city,category,when_text,title,body,created_at,private_only,hidden,comments_open)
    VALUES('author','test','Delhi','Other','Today','text','test',1,1,1,0)`);
  await assert.rejects(db.run('UPDATE reports SET hidden=0'));
  await assert.rejects(db.run('UPDATE reports SET comments_open=1'));
  for (const age of [29, 31])
    await db.run(`INSERT INTO agent_leads(id,agent,request_id,fingerprint,payload,created_at)
      VALUES(?,'demo',?,'hash','{}',?)`, randomUUID(), randomUUID(), Date.now() - age * 86400000);
  assert.equal((await purgeLeads(db)).changes, 1);
  assert.equal((await db.get('SELECT count(*) n FROM agent_leads')).n, 1);
});
