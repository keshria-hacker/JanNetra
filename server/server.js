import { configureAgents, registerLeads } from './leads.js';
import sharp from 'sharp';
import Fastify from 'fastify';
import jwt from '@fastify/jwt';
import rateLimit from '@fastify/rate-limit';
import multipart from '@fastify/multipart';
import crypto from 'node:crypto';
import fs from 'node:fs';
import { photoStore } from './photos.js';
import { pathToFileURL } from 'node:url';
import { adminAccess } from './admin-access.js';
import { monitor } from './monitor.js';
import { openStore } from './store.js';

export const CITIES = ['Delhi', 'Mumbai', 'Bengaluru', 'Bhopal', 'Kerala', 'Other city'];
// Stable public labels. Never derive stored locations from the host locale or a client IP.
const places = JSON.parse(fs.readFileSync(new URL('./places.json', import.meta.url), 'utf8'));
const regions = new Set(places.regions);
const currencies = new Set(places.currencies);
export const CATEGORIES = ['Police', 'Traffic', 'Ration (PDS)', 'Government office', 'Hospital', 'School', 'Procurement', 'Public works', 'Courts', 'Elections', 'Licensing', 'Other'];
const WHEN = ['Just now', 'Today', 'This week', 'This month', 'Earlier', 'Not sure'];
const ADJ = ['Quiet', 'Steady', 'Bright', 'Calm', 'Sharp', 'Patient', 'Honest', 'Careful'];
const NOUN = ['Witness', 'Lantern', 'Heron', 'Banyan', 'Compass', 'Monsoon', 'Sparrow', 'Ledger'];
const pick = (a) => a[crypto.randomInt(a.length)];
const makeAlias = () => `${pick(ADJ)} ${pick(NOUN)} ${crypto.randomInt(100, 1000)}`;
// Public activity is dated by UTC day. Preserve exact times in internal records.
const publicDay = timestamp => Math.floor(timestamp / 86400000) * 86400000;
const sha = (s) => crypto.createHash('sha256').update(s).digest('hex');

export async function build(env = process.env) {
  if (env.NODE_ENV === 'production') {
    for (const k of ['JWT_SECRET', 'ADMIN_KEY']) {
      if (!env[k] || env[k].trim().length < 24 || env[k].trim().startsWith('change-me'))
        throw new Error(`Set ${k} to a random string of at least 24 characters`);
    }
  }
  if (env.ADMIN_KEY && env.ADMIN_KEY === env.JWT_SECRET) throw new Error('Use separate admin and token secrets');
  const versionCode = Number(env.APK_VERSION_CODE || 0);
  const tag = env.APK_RELEASE_TAG || '';
  if ((versionCode || tag || env.APK_VERSION_CODE) &&
      (!Number.isSafeInteger(versionCode) || versionCode < 1 || !/^v[0-9]+[.][0-9]+[.][0-9]+$/.test(tag)))
    throw new Error('Set APK_VERSION_CODE and APK_RELEASE_TAG together, e.g. 3 and v0.4.0');
  const testHost = env.RENDER_TEST === '1';
  const strictReview = testHost || env.NODE_ENV === 'production';
  const hold = strictReview || env.REVIEW_FIRST !== '0';
  const flagThreshold = Number(env.FLAG_THRESHOLD ?? 5);
  const flagMinAgeMs = Number(env.FLAG_MIN_AGE_HOURS ?? 24) * 3600e3;
  if (env.REQUIRE_CLOUD === '1' && (!env.DATABASE_URL || !env.SUPABASE_URL))
    throw new Error('PostgreSQL and private photo storage are required for this deployment');
  const sources = configureAgents(env);
  const photos = photoStore(env);
  await photos.check();
  const db = await openStore(env);
  const adminKey = env.ADMIN_KEY?.startsWith('change-me') ? '' : env.ADMIN_KEY;
  // logger is OFF on purpose: no IP addresses or request lines are ever written to disk.
  const app = Fastify({ logger: false, bodyLimit: 64 * 1024, trustProxy: testHost ? 1 : env.TRUST_PROXY === '1' ? 'loopback' : false });
  app.addHook('onRequest', async (req, reply) => {
    reply.headers({
      'cache-control': 'no-store', 'referrer-policy': 'no-referrer',
      'x-content-type-options': 'nosniff', 'x-frame-options': 'DENY',
      'cross-origin-resource-policy': 'same-origin',
      'permissions-policy': 'camera=(), microphone=(), geolocation=()',
    });
  });
  app.setErrorHandler((error, req, reply) => {
    if (error.statusCode === 503 || error.code === 'ECONNREFUSED' || error.code === 'ETIMEDOUT')
      return reply.header('Retry-After', '15').code(503).send({ error: 'temporarily_unavailable' });
    const code = error.statusCode >= 400 && error.statusCode < 500 ? error.statusCode : 500;
    reply.code(code).send({ error: code === 500 ? 'service_error' : 'request_rejected' });
  });
  const clients = new Set(); // live SSE connections

  // Accept an empty body with a JSON content type (many clients send that on plain POSTs).
  app.addContentTypeParser('application/json', { parseAs: 'string' }, (req, body, done) => {
    try { done(null, body ? JSON.parse(body) : {}); } catch (e) { e.statusCode = 400; done(e); }
  });
  // Plugins must finish loading before any route is declared, or rate limits are silently skipped.
  await app.register(jwt, { secret: env.JWT_SECRET && !env.JWT_SECRET.startsWith('change-me') ? env.JWT_SECRET : crypto.randomBytes(32).toString('hex'), sign: { expiresIn: '15m' } });
  await app.register(multipart, { limits: { fileSize: 5 * 1024 * 1024, files: 1 } });
  await app.register(rateLimit, {
    max: 600, timeWindow: '1 minute',
    keyGenerator: (req) => req.ip, // held in memory only. Never key on a header the caller controls.
  });

  const alert = (userId, text) =>
    db.run('INSERT INTO alerts(user_id,text,created_at) VALUES (?,?,?)', userId, text, Date.now());
  const push = (event, data) => {
    const msg = `event: ${event}\ndata: ${JSON.stringify(data)}\n\n`;
    for (const c of clients) if (!c.write(msg)) c.destroy();
  };
  const tokens = (id) => ({
    accessToken: app.jwt.sign({ sub: id }),
    refreshToken: crypto.randomBytes(32).toString('base64url'),
  });
  const issue = async (user, presentedHash = null) => {
    const t = tokens(user.id);
    // The token just used stays valid until the new one is used, so a lost response does not lose the account.
    await db.run('UPDATE users SET refresh_hash=?, prev_refresh_hash=? WHERE id=?', sha(t.refreshToken), presentedHash, user.id);
    return { userId: user.id, alias: user.alias, ...t };
  };

  app.decorate('auth', async (req, reply) => {
    try {
      await req.jwtVerify();
    } catch { return reply.code(401).send({ error: 'unauthorized' }); }
    const u = await db.get('SELECT id, alias, banned FROM users WHERE id=?', req.user.sub);
    if (!u) return reply.code(401).send({ error: 'unauthorized' });
    if (u.banned) return reply.code(403).send({ error: 'banned' }); // 403 so the app does not make a new account
    req.me = u;
  });
  const desk = adminAccess(adminKey);
  desk.register(app);
  const isAdmin = desk.authorized;
  const admin = async (req, reply) => {
    if (!isAdmin(req)) return reply.code(403).send({ error: 'forbidden' });
  };
  // Per-person limits run after auth, so people behind one mobile-network IP do not block each other.
  const perUser = (max) => ({ max, timeWindow: '1 hour', hook: 'preHandler', keyGenerator: (req) => req.me?.id || req.ip });
  const A = { preHandler: app.auth };

  const view = (r, me) => ({
    id: r.id, alias: r.alias, city: r.city, category: r.category, whenText: r.when_text,
    title: r.title, body: r.body, status: r.status, confirmations: r.confirmations,
    commentCount: r.comment_count ?? 0, office: r.office,
    // Old clients prefix amount with ₹. Expose other currencies only to newer clients.
    amount: r.amount?.includes(' ') ? null : r.amount,
    reportedAmount: r.amount?.includes(' ') ? r.amount : null,
    photoUrl: r.media_id ? `/media/${r.media_id}.jpg` : null, evidenceHash: r.evidence_hash,
    mine: r.user_id === me, commentsOpen: !!r.comments_open, officialResponse: r.official_response,
    confirmedByMe: !!r.confirmed_by_me, createdAt: publicDay(r.created_at),
  });

  // ---------- auth ----------
  app.post('/v1/auth/anonymous', { config: { rateLimit: { max: Number(env.SIGNUPS_PER_HOUR || 30), timeWindow: '1 hour' } } }, async (req, reply) => {
    // Hook for Play Integrity: verify req.headers['x-integrity-token'] here before creating the account.
    const user = { id: crypto.randomUUID(), alias: makeAlias() };
    const account = await db.transaction(async () => {
      await db.run('INSERT INTO users(id,alias,created_at) VALUES (?,?,?)', user.id, user.alias, Date.now());
      return issue(user);
    });
    return reply.code(201).send(account);
  });
  app.post('/v1/auth/refresh', async (req, reply) => {
    const t = req.body?.refreshToken;
    const h = typeof t === 'string' ? sha(t) : null;
    if (!h) return reply.code(401).send({ error: 'unauthorized' });
    const u = await db.transaction(async () => {
      const row = await db.get('SELECT id,alias,banned FROM users WHERE refresh_hash=? OR prev_refresh_hash=?' +
        (db.pg ? ' FOR UPDATE' : ''), h, h);
      if (!row || row.banned) return row;
      return issue(row, h);
    });
    if (!u) return reply.code(401).send({ error: 'unauthorized' });
    if (u.banned) return reply.code(403).send({ error: 'banned' });
    return u;
  });

  // ---------- me ----------
  // The queue survives storage outages. Deleted objects lose API access immediately.
  const cleanup = async () => {
    for (const { file } of await db.all('SELECT file FROM photo_cleanup LIMIT 100')) {
      await photos.remove(file);
      await db.run('DELETE FROM photo_cleanup WHERE file=?', file);
    }
  };
  const erase = async (id, account) => {
    await db.transaction(async () => {
      if (db.pg) await db.get('SELECT id FROM users WHERE id=? FOR UPDATE', id);
      await db.run('INSERT INTO photo_cleanup(file) SELECT file FROM media WHERE user_id=? ON CONFLICT DO NOTHING', id);
      if (account) await db.run('DELETE FROM users WHERE id=?', id);
      else {
        await db.run('DELETE FROM reports WHERE user_id=?', id);
        await db.run('DELETE FROM media WHERE user_id=?', id);
      }
    });
    await cleanup().catch(() => console.warn('Photo removal pending retry'));
  };

  app.get('/v1/me', A, async (req) => {
    const id = req.me.id;
    const reports = (await db.get('SELECT COUNT(*) n FROM reports WHERE user_id=?', id)).n;
    const confirmed = (await db.get('SELECT COUNT(*) n FROM confirmations WHERE user_id=?', id)).n;
    return { userId: id, alias: req.me.alias, reports, confirmed, trusted: reports >= 2 || confirmed >= 5 };
  });
  app.post('/v1/me/alias', A, async (req) => {
    const alias = makeAlias(); // The database still links past and future posts.
    await db.run('UPDATE users SET alias=? WHERE id=?', alias, req.me.id);
    return { alias };
  });
  // Never return a private narrative, photo URL, alias or account identifier here.
  app.get('/v1/me/reports', A, async req =>
    (await db.all(`SELECT id,city,category,status,hidden,reviewed,revision,appeal,private_only,review_reason AS reason
      FROM reports WHERE user_id=? ORDER BY id DESC LIMIT 50`, req.me.id))
      .map(({ private_only, ...row }) => private_only ? { ...row, privateOnly: true } : row));
  // Only an owner can requeue a hidden decision, once. The compare-and-set also
  // protects against a concurrent publication or two phones retrying together.
  app.post('/v1/me/reports/:id/appeal', A, async (req, reply) => {
    const id = Number(req.params.id);
    const revision = req.body?.revision;
    if (!Number.isSafeInteger(id) || id < 1 || !Number.isSafeInteger(revision) || revision < 0 ||
        Object.keys(req.body).length !== 1) return reply.code(400).send({ error: 'bad_review_request' });
    const accepted = await db.transaction(async () => {
      const result = await db.run(`UPDATE reports SET appeal=1,revision=revision+1
        WHERE id=? AND user_id=? AND hidden=1 AND reviewed=1 AND private_only=0 AND appeal=0 AND revision=?`,
        id, req.me.id, revision);
      if (!result.changes) return false;
      await alert(req.me.id, 'Report #' + id + ' is awaiting a second review.');
      return true;
    });
    if (!accepted) return reply.code(409).send({ error: 'review_unavailable' });
    return reply.code(204).send();
  });
  app.delete('/v1/me/reports/:id', A, async (req, reply) => {
    const id = Number(req.params.id);
    if (!Number.isSafeInteger(id) || id < 1) return reply.code(400).send({ error: 'bad_id' });
    const removed = await db.transaction(async () => {
      const row = await db.get('DELETE FROM reports WHERE id=? AND user_id=? RETURNING media_id', id, req.me.id);
      if (!row) return false;
      if (row.media_id) {
        const photo = await db.get(`DELETE FROM media WHERE id=? AND user_id=?
          AND NOT EXISTS (SELECT 1 FROM reports WHERE media_id=?) RETURNING file`, row.media_id, req.me.id, row.media_id);
        if (photo) await db.run('INSERT INTO photo_cleanup VALUES (?) ON CONFLICT DO NOTHING', photo.file);
      }
      return true;
    });
    if (!removed) return reply.code(404).send({ error: 'not_found' });
    await cleanup().catch(() => console.warn('Photo removal pending retry'));
    return reply.code(204).send();
  });
  app.delete('/v1/me/reports', A, async (req, reply) => {
    await erase(req.me.id, false);
    return reply.code(204).send();
  });
  app.delete('/v1/me', A, async (req, reply) => {
    await erase(req.me.id, true);
    return reply.code(204).send();
  });
  app.get('/v1/alerts', A, async (req) =>
    db.all('SELECT text, created_at "createdAt" FROM alerts WHERE user_id=? ORDER BY id DESC LIMIT 50', req.me.id));

  // Expire unsubmitted uploads, in bounded batches. Recheck references at deletion.
  const expireMedia = async () => {
    const stale = await db.all(`SELECT id,file FROM media WHERE created_at < ?
      AND NOT EXISTS (SELECT 1 FROM reports WHERE media_id=media.id) LIMIT 100`, Date.now() - 86400000);
    for (const item of stale) {
      await db.transaction(async () => {
        if (db.pg) await db.get('SELECT id FROM media WHERE id=? FOR UPDATE', item.id);
        const removed = await db.run(`DELETE FROM media WHERE id=? AND NOT EXISTS
        (SELECT 1 FROM reports WHERE media_id=?)`, item.id, item.id);
        if (removed.changes) await db.run('INSERT INTO photo_cleanup VALUES (?) ON CONFLICT DO NOTHING', item.file);
      });
    }
    await cleanup();
  };
  const sweep = setInterval(() => expireMedia().catch(() => console.error('Media cleanup failed')), 900000);
  sweep.unref();
  app.addHook('preClose', async () => { clearInterval(sweep); });

  // ---------- media ----------
  app.post('/v1/media', { ...A, config: { rateLimit: perUser(15) } }, async (req, reply) => {
    const part = await req.file();
    if (!part || part.mimetype !== 'image/jpeg') return reply.code(415).send({ error: 'jpeg_only' });
    const raw = await part.toBuffer();
    let buf;
    try {
      const image = sharp(raw, { limitInputPixels: 16_000_000, failOn: 'warning' });
      if ((await image.metadata()).format !== 'jpeg') throw new Error();
      // Decode and re-encode to discard EXIF, embedded thumbnails and other metadata.
      buf = await image.rotate().resize({ width: 2048, height: 2048, fit: 'inside',
        withoutEnlargement: true }).jpeg({ quality: 88 }).toBuffer();
    } catch {
      return reply.code(415).send({ error: 'invalid_jpeg' });
    }
    const id = crypto.randomUUID();
    const hash = sha(buf);
    const filename = id + '.jpg';
    await photos.put(filename, buf);
    try {
      await db.run('INSERT INTO media(id,user_id,file,sha256,created_at) VALUES (?,?,?,?,?)', id, req.me.id, id + '.jpg', hash, Date.now());
    } catch (error) {
      await photos.remove(filename);
      throw error;
    }
    return reply.code(201).send({ mediaId: id, sha256: hash });
  });
  app.get('/media/:file', async (req, reply) => {
    const f = req.params.file;
    if (!/^[0-9a-f-]{36}\.jpg$/.test(f)) return reply.code(404).send();
    const owner = await db.get('SELECT hidden FROM reports WHERE media_id=?', f.slice(0, -4));
    if (!owner || (owner.hidden && !isAdmin(req))) return reply.code(404).send(); // taken-down photos stop being served
    const bytes = await photos.get(f);
    if (!bytes) return reply.code(404).send();
    return reply.type('image/jpeg').send(bytes);
  });

  // ---------- reports ----------
  const baseSelect = `SELECT r.*, (SELECT COUNT(*) FROM comments c WHERE c.report_id=r.id) comment_count,
    EXISTS(SELECT 1 FROM confirmations f WHERE f.report_id=r.id AND f.user_id=@me) confirmed_by_me FROM reports r`;

  app.get('/v1/reports', A, async (req) => {
    const one = (v) => (typeof v === 'string' ? v : undefined); // repeated query keys arrive as arrays
    const city = one(req.query.city), type = one(req.query.type), q = one(req.query.q);
    const sort = one(req.query.sort) || 'new', before = one(req.query.before), limit = one(req.query.limit) || '20';
    const lim = Math.min(Math.max(parseInt(limit, 10) || 20, 1), 50);
    const where = ['r.hidden=0']; const p = { me: req.me.id };
    if (city) { where.push('r.city=@city'); p.city = city; }
    if (type) { where.push('r.category=@type'); p.type = type; }
    if (q) { where.push('(r.title LIKE @q OR r.body LIKE @q)'); p.q = `%${String(q).slice(0, 60)}%`; }
    if (before && sort === 'new') { where.push('r.id < @before'); p.before = Number(before) || 0; }
    const order = sort === 'top' ? 'r.confirmations DESC, r.id DESC' : 'r.id DESC';
    const rows = await db.all(`${baseSelect} WHERE ${where.join(' AND ')} ORDER BY ${order} LIMIT ${lim + 1}`, p);
    const items = rows.slice(0, lim).map((r) => view(r, req.me.id));
    return { items, nextCursor: rows.length > lim && sort === 'new' ? items[items.length - 1].id : null };
  });

  app.get('/v1/reports/:id', A, async (req, reply) => {
    const r = await db.get(`${baseSelect} WHERE r.id=@id AND r.hidden=0`, { id: req.params.id, me: req.me.id });
    return r ? view(r, req.me.id) : reply.code(404).send({ error: 'not_found' });
  });

  const createReport = privateOnly => async (req, reply) => {
    const pending = privateOnly || hold;
    // Do not silently discard a caller's audience choice on the wrong endpoint.
    if (Object.hasOwn(req.body || {}, 'privateOnly'))
      return reply.code(400).send({ error: 'choose_report_route' });
    const b = req.body || {};
    const body = typeof b.body === 'string' ? b.body.trim() : '';
    if (['mediaId', 'amount', 'office'].some(key => b[key] != null && typeof b[key] !== 'string'))
      return reply.code(400).send({ error: 'bad_field' });
    if (body.length < 20 || body.length > 500) return reply.code(400).send({ error: 'body_length' });
    if ((!CITIES.includes(b.city) && !regions.has(b.city)) || !CATEGORIES.includes(b.category) || !WHEN.includes(b.whenText))
      return reply.code(400).send({ error: 'bad_field' });
    if (b.requestId != null) {
      if (typeof b.requestId !== 'string' || !/^[a-f0-9-]{36}$/.test(b.requestId))
        return reply.code(400).send({ error: 'bad_request_id' });
    }
    const title = body.split(/[.!?\n]/)[0].trim().slice(0, 90) || body.slice(0, 90);
    const amount = b.amount || null;
    if (amount) {
      const valid = regions.has(b.city) || (b.city === 'Other city' && amount.includes(' '))
        ? /^[A-Z]{3} [0-9]{1,9}$/.test(amount) && currencies.has(amount.slice(0, 3))
        : /^[0-9]{1,9}$/.test(amount);
      if (!valid) return reply.code(400).send({ error: 'bad_amount' });
    }
    const { row: r, replay } = await db.transaction(async () => {
      // Serialize retries, bans and deletion against this account.
      const user = await db.get('SELECT banned FROM users WHERE id=?' + (db.pg ? ' FOR UPDATE' : ''), req.me.id);
      if (!user || user.banned) throw Object.assign(new Error('Unavailable account'), { statusCode: 403 });
      if (b.requestId) {
        const prior = await db.get(`${baseSelect} WHERE r.user_id=@me AND r.request_id=@key`, { me: req.me.id, key: b.requestId });
        if (prior && Boolean(prior.private_only) !== privateOnly)
          throw Object.assign(new Error('Audience changed'), { statusCode: 409 });
        if (prior) return { row: prior, replay: true };
      }
      let mediaId = null, evidenceHash = null;
      if (b.mediaId) {
        const m = await db.get('SELECT id,sha256 FROM media WHERE id=? AND user_id=? AND NOT EXISTS (SELECT 1 FROM reports WHERE media_id=media.id)' +
          (db.pg ? ' FOR UPDATE' : ''), b.mediaId, req.me.id);
        if (!m) throw Object.assign(new Error('Invalid media'), { statusCode: 400 });
        mediaId = m.id;
        evidenceHash = m.sha256;
      }
      const info = await db.get(`INSERT INTO reports(user_id,alias,city,category,when_text,title,body,office,amount,media_id,evidence_hash,comments_open,created_at,hidden,private_only,request_id)
        VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) RETURNING id`, req.me.id, privateOnly || b.freshAlias === true ? makeAlias() : req.me.alias, b.city, b.category, b.whenText, title, body,
        b.office ? String(b.office).slice(0, 80) : null, amount, mediaId,
        evidenceHash, privateOnly || b.commentsOpen === false ? 0 : 1, Date.now(), Number(pending), Number(privateOnly), b.requestId ?? null);
      await alert(req.me.id, 'Report #' + info.id + (pending ? ' is private pending review.' : ' is now public.'));
      return { row: await db.get(`${baseSelect} WHERE r.id=@id`, { id: info.id, me: req.me.id }) };
    });
    if (replay) return view(r, req.me.id);
    if (!pending) push('report', { id: r.id, city: r.city });
    return reply.code(201).send(view(r, req.me.id));
  };
  const reportOptions = () => ({ ...A, config: { rateLimit: perUser(Number(env.REPORTS_PER_HOUR || 10)) } });
  app.post('/v1/reports', reportOptions(), createReport(false));
  app.post('/v1/private-reports', reportOptions(), createReport(true));

  app.post('/v1/reports/:id/confirm', A, async (req, reply) => {
    const result = await db.transaction(async () => {
      const r = await db.get('SELECT id,user_id,confirmations FROM reports WHERE id=? AND hidden=0' +
        (db.pg ? ' FOR UPDATE' : ''), req.params.id);
      if (!r) throw Object.assign(new Error(), { statusCode: 404 });
      if (r.user_id === req.me.id) throw Object.assign(new Error(), { statusCode: 403 });
      const ins = await db.run('INSERT INTO confirmations(report_id,user_id) VALUES (?,?) ON CONFLICT DO NOTHING', r.id, req.me.id);
      if (ins.changes) {
        await db.run('UPDATE reports SET confirmations=confirmations+1 WHERE id=?', r.id);
        r.confirmations++;
        if (r.confirmations % 10 === 0) await alert(r.user_id, `${r.confirmations} people confirmed your report.`);
      }
      return { id: r.id, confirmations: r.confirmations, changed: ins.changes };
    });
    if (result.changed) push('confirm', { id: result.id, confirmations: result.confirmations });
    return { confirmations: result.confirmations };
  });

  app.get('/v1/reports/:id/comments', A, async (req, reply) => {
    if (!await db.get('SELECT 1 FROM reports WHERE id=? AND hidden=0', req.params.id)) return reply.code(404).send({ error: 'not_found' });
    const comments = await db.all('SELECT id, alias, text, created_at "createdAt" FROM comments WHERE report_id=? ORDER BY id LIMIT 200', req.params.id);
    return comments.map(c => ({ ...c, createdAt: publicDay(c.createdAt) }));
  });

  app.post('/v1/reports/:id/comments', { ...A, config: { rateLimit: perUser(30) } }, async (req, reply) => {
    const text = String(req.body?.text || '').trim();
    if (!text || text.length > 300) return reply.code(400).send({ error: 'text_length' });
    const comment = await db.transaction(async () => {
      const r = await db.get('SELECT id,user_id,alias,comments_open FROM reports WHERE id=? AND hidden=0' +
        (db.pg ? ' FOR UPDATE' : ''), req.params.id);
      if (!r) throw Object.assign(new Error('Missing report'), { statusCode: 404 });
      if (!r.comments_open) throw Object.assign(new Error('Comments disabled'), { statusCode: 403 });
      let alias = r.alias;
      if (r.user_id !== req.me.id) {
        // Ignore account aliases from legacy comments. Only reuse a thread-specific name.
        const prior = await db.get('SELECT alias FROM comments WHERE report_id=? AND user_id=? ORDER BY id DESC LIMIT 1', r.id, req.me.id);
        alias = /^Reader [a-f0-9]{8}$/.test(prior?.alias) ? prior.alias : 'Reader ' + crypto.randomBytes(4).toString('hex');
        await alert(r.user_id, 'Someone commented on report #' + r.id + '.');
      }
      const createdAt = Date.now();
      const info = await db.get('INSERT INTO comments(report_id,user_id,alias,text,created_at) VALUES (?,?,?,?,?) RETURNING id',
        r.id, req.me.id, alias, text, createdAt);
      return { id: info.id, alias, text, createdAt: publicDay(createdAt) };
    });
    return reply.code(201).send(comment);
  });

  app.post('/v1/reports/:id/flag', A, async (req, reply) => {
    const r = await db.get('SELECT id FROM reports WHERE id=? AND hidden=0', req.params.id);
    if (!r) return reply.code(404).send({ error: 'not_found' });
    await db.transaction(async () => {
      const ins = await db.run('INSERT INTO flags(report_id,user_id) VALUES (?,?) ON CONFLICT DO NOTHING', r.id, req.me.id);
      if (ins.changes) {
        await db.run('UPDATE reports SET flags=flags+1,revision=revision+1 WHERE id=?', r.id);
        // Only flags from accounts older than the minimum age count, so new throwaway accounts cannot silence a report.
        // A report a moderator has already reviewed is never hidden automatically.
        await db.run(`UPDATE reports SET hidden=1 WHERE id=@id AND reviewed=0 AND (SELECT COUNT(*) FROM flags f
          JOIN users u ON u.id=f.user_id WHERE f.report_id=@id AND u.created_at<=@cut) >= @min`, { id: r.id, cut: Date.now() - flagMinAgeMs, min: flagThreshold });
      }
    });
    return reply.code(204).send();
  });

  app.get('/v1/stats', A, async () => ({
    total: (await db.get('SELECT COUNT(*) n FROM reports WHERE hidden=0')).n,
    verified: (await db.get('SELECT COUNT(*) n FROM reports WHERE hidden=0 AND status>=1')).n,
    actionTaken: (await db.get('SELECT COUNT(*) n FROM reports WHERE hidden=0 AND status=3')).n,
    cities: await db.all('SELECT city name, COUNT(*) n FROM reports WHERE hidden=0 GROUP BY city ORDER BY n DESC'),
    categories: await db.all('SELECT category name, COUNT(*) n FROM reports WHERE hidden=0 GROUP BY category ORDER BY n DESC'),
    offices: await db.all("SELECT office name, COUNT(*) n FROM reports WHERE hidden=0 AND office IS NOT NULL GROUP BY office ORDER BY n DESC LIMIT 10"),
  }));

  // Live updates: the app can keep this open and refresh the feed when it hears an event.
  app.get('/v1/stream', A, (req, reply) => {
    if (clients.size >= 500) return reply.code(503).send({ error: 'stream_capacity' });
    reply.hijack();
    reply.raw.writeHead(200, { 'content-type': 'text/event-stream', 'cache-control': 'no-cache', connection: 'keep-alive' });
    reply.raw.write('retry: 5000\n\n');
    clients.add(reply.raw);
    const beat = setInterval(() => reply.raw.write(': ping\n\n'), 25000);
    const expiry = setTimeout(() => reply.raw.end(), Math.max(0, req.user.exp * 1000 - Date.now()));
    reply.raw.on('close', () => {
      clearInterval(beat);
      clearTimeout(expiry);
      clients.delete(reply.raw);
    });
  });

  // ---------- moderation (your team) ----------
  for (const [route, file, type] of [
    ['/admin', 'admin.html', 'text/html'],
    ['/admin/style.css', 'admin.css', 'text/css'],
    ['/admin/panel.js', 'admin.js', 'text/javascript'],
    ['/admin/session.js', 'session.js', 'text/javascript'],
    ['/admin/review.js', 'review.js', 'text/javascript'],
    ['/admin/leads.js', 'leads.js', 'text/javascript'],
    ['/admin/manifest.webmanifest', 'admin.webmanifest', 'application/manifest+json'],
    ['/admin/desk.svg', 'desk.svg', 'image/svg+xml'],
    ['/admin/icon.svg', 'icon.svg', 'image/svg+xml'],
  ]) {
    let asset = fs.readFileSync(new URL('./public/' + file, import.meta.url), 'utf8');
    if (testHost && route === '/admin') {
      asset = asset.replace('<!-- test notice -->', '<p class="test" role="alert">Temporary test server · Fictional data only. Reports may disappear.</p>');
    }
    app.get(route, async (req, reply) => reply.type(type + '; charset=utf-8')
      .header('content-security-policy', "default-src 'none'; connect-src 'self'; script-src 'self'; worker-src 'none'; style-src 'self'; manifest-src 'self'; img-src 'self' blob:; frame-ancestors 'none'; base-uri 'none'; form-action 'none'")
      .send(asset));
  }
  for (const size of [192, 512]) {
    const icon = await sharp(fs.readFileSync(new URL('./public/icon.svg', import.meta.url)))
      .resize(size, size).png().toBuffer();
    app.get(`/admin/icon-${size}.png`, async (req, reply) => reply.type('image/png').send(icon));
  }
  const revisionRequired = req => strictReview || !!req.headers['x-admin-session'];
  const team = { preHandler: admin, config: { rateLimit: { max: 90, timeWindow: '1 minute' } } };
  await registerLeads(app, db, team, sources);
  const filters = new Map([
    ['todo', '(reviewed=0 OR flags>0 OR appeal=1)'], ['appeals', 'appeal=1'], ['flagged', 'flags>0'],
    ['restricted', 'private_only=1'], ['hidden', 'hidden=1'], ['visible', 'hidden=0'], ['all', '1=1'],
  ]);
  app.get('/admin/counts', team, async () => db.get(`SELECT
    COUNT(CASE WHEN reviewed=0 OR flags>0 OR appeal=1 THEN 1 END) todo,
    COUNT(CASE WHEN appeal=1 THEN 1 END) appeals,
    COUNT(CASE WHEN flags>0 THEN 1 END) flagged,
    COUNT(CASE WHEN hidden=0 THEN 1 END) published FROM reports`));
  app.get('/admin/queue', team, async (req, reply) => {
    const reportId = req.query.id === undefined ? null : Number(req.query.id);
    if (reportId !== null && (!Number.isSafeInteger(reportId) || reportId < 1))
      return reply.code(400).send({ error: 'bad_id' });
    const filter = filters.get(req.query.show ?? 'all');
    const cursor = Number(req.query.before ?? Number.MAX_SAFE_INTEGER);
    if (!filter || !Number.isSafeInteger(cursor) || cursor <= 0)
      return reply.code(400).send({ error: 'bad_filter' });
    return (await db.all(`SELECT id, revision, city, category, body, office, amount, status, confirmations,
      flags, hidden, reviewed, appeal, private_only, review_reason AS reason, official_response "officialResponse", media_id "mediaId",
      ${db.pg ? "to_char(to_timestamp(created_at / 1000) AT TIME ZONE 'UTC','YYYY-MM-DD')" : "date(created_at / 1000, 'unixepoch')"} AS "day"
      FROM reports WHERE ${filter} AND id < ? ${reportId ? 'AND id=?' : ''} ORDER BY id DESC LIMIT 25`,
    cursor, ...(reportId ? [reportId] : [])))
      .map(({ mediaId, private_only, ...r }) => ({ ...r, privateOnly: !!private_only, photoUrl: mediaId ? `/media/${mediaId}.jpg` : null }));
  });

  const reasons = new Set(['privacy','details','duplicate','scope','safety']);
  const moderate = (r, changes) => db.transaction(async () => {
    const { status, hidden, officialResponse } = changes;
    const updated = await db.run('UPDATE reports SET revision=revision+1 WHERE id=? AND revision=?', r.id, r.revision);
    if (!updated.changes) throw Object.assign(new Error('Stale review'), { statusCode: 409 });
    if (status !== undefined && status !== r.status) {
      await db.run('UPDATE reports SET status=? WHERE id=?', status, r.id);
      await alert(r.user_id, 'Report #' + r.id + ' · ' + ['In review', 'Verified', 'Sent to authority', 'Action taken'][status]);
    }
    if (hidden !== undefined) {
      await db.run('DELETE FROM flags WHERE report_id=?', r.id);
      const reason = hidden ? (changes.reason ?? null) : null;
      await db.run(`UPDATE reports SET hidden=?, flags=0, reviewed=1, review_reason=?,
        appeal=CASE WHEN appeal=1 THEN 2 ELSE appeal END WHERE id=?`, hidden, reason, r.id);
      if (hidden && (r.appeal === 1 || !r.reviewed || r.review_reason !== reason)) {
        await alert(r.user_id, 'Report #' + r.id + (r.appeal === 1
          ? ' remains private after a second review.' : ' was reviewed. Check My reports for details.'));
      } else if (hidden !== r.hidden) await alert(r.user_id, 'Report #' + r.id + (hidden ? ' is hidden.' : ' is now public.'));
    }
    if (officialResponse !== undefined)
      await db.run('UPDATE reports SET official_response=? WHERE id=?', officialResponse.trim() || null, r.id);
  });
  app.post('/admin/reports/:id', team, async (req, reply) => {
    const r = await db.get('SELECT id,user_id,city,hidden,private_only,status,revision,appeal,reviewed,review_reason FROM reports WHERE id=?', req.params.id);
    if (!r) return reply.code(404).send({ error: 'not_found' });
    const { status, hidden, officialResponse, revision } = req.body || {};
    if (r.private_only && (hidden !== 1 || status !== undefined || officialResponse !== undefined || !req.body.reason))
      return reply.code(400).send({ error: 'reviewers_only' });
    if ((revisionRequired(req) || revision !== undefined || r.appeal === 1 || req.body?.reason !== undefined) && r.revision !== revision)
      return reply.code(409).send({ error: 'stale_review' });
    if ((req.body?.reason !== undefined && (hidden !== 1 || (!reasons.has(req.body.reason) && !(r.private_only && req.body.reason === 'recorded')))) ||
        ((revisionRequired(req) || r.appeal === 1) && hidden === 1 && !req.body.reason))
      return reply.code(400).send({ error: 'bad_reason' });
    if ((status === undefined && hidden === undefined && officialResponse === undefined) ||
        (status !== undefined && ![0, 1, 2, 3].includes(status)) ||
        (hidden !== undefined && ![0, 1].includes(hidden)) ||
        (officialResponse !== undefined && (typeof officialResponse !== 'string' || officialResponse.length > 500)))
      return reply.code(400).send({ error: 'bad_change' });
    if (hidden === 0 && (await db.get('SELECT banned FROM users WHERE id=?', r.user_id))?.banned)
      return reply.code(409).send({ error: 'author_banned' });
    await moderate(r, req.body);
    if (r.hidden && hidden === 0) push('report', { id: r.id, city: r.city });
    return { ok: true };
  });
  const ban = id => db.transaction(async () => {
    await db.run('UPDATE users SET banned=1 WHERE id=?', id);
    await db.run('UPDATE reports SET hidden=1,reviewed=1,flags=0,appeal=CASE WHEN appeal=1 THEN 2 ELSE appeal END,revision=revision+1 WHERE user_id=?', id);
    await db.run('DELETE FROM flags WHERE report_id IN (SELECT id FROM reports WHERE user_id=?)', id);
  });
  app.post('/admin/reports/:id/ban', team, async (req, reply) => {
    return db.transaction(async () => {
      const report = await db.get('SELECT user_id, revision FROM reports WHERE id=?' + (db.pg ? ' FOR UPDATE' : ''), req.params.id);
      if (!report) return reply.code(404).send({ error: 'not_found' });
      if ((revisionRequired(req) || req.body?.revision !== undefined) &&
          req.body?.revision !== report.revision) return reply.code(409).send({ error: 'stale_review' });
      await ban(report.user_id);
      return { ok: true };
    });
  });
  app.post('/admin/users/:id/ban', team, async (req, reply) => {
    if (!desk.hasKey(req)) return reply.code(403).send({ error: 'forbidden' });
    await ban(req.params.id);
    return { ok: true };
  });

  const health = monitor(db, photos);
  app.get('/v1/places', async () => ({ ...places, privateReports: true, categories: CATEGORIES, whenOptions: WHEN }));
  app.get('/v1/release', async () => ({ versionCode, tag }));
  app.get('/admin/health', team, async () => ({
    ...await health.check(),
    deployment: {
      testHost, reviewFirst: hold, cloudRequired: env.REQUIRE_CLOUD === '1',
      hostedDatabase: Boolean(db.pg), hostedPhotos: Boolean(env.SUPABASE_URL),
      updateTag: tag || null,
    },
    databaseType: db.pg ? 'PostgreSQL' : 'SQLite',
    photoStorage: env.SUPABASE_URL ? 'Supabase' : 'Local disk',
  }));
  app.get('/health', async (req, reply) => {
    const { ok } = await health.check();
    if (!ok) reply.code(503);
    return testHost ? { ok, service: 'jannetra-test' } : { ok };
  });
  app.addHook('preClose', async () => { await health.close(); });
  app.addHook('preClose', async () => { for (const c of clients) c.end(); });
  app.addHook('onClose', async () => { await db.close(); });
  return app;
}

// pathToFileURL makes this work on Windows and in folders with spaces.
if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  process.umask(0o077);
  const app = await build().catch(() => {
    console.error('Startup failed. Check server settings, database migrations and access to private photo storage.');
    process.exit(1);
  });
  const port = Number(process.env.PORT || 8787);
  await app.listen({ port, host: process.env.HOST || '127.0.0.1' });
  for (const signal of ['SIGINT', 'SIGTERM']) process.once(signal, () => app.close());
  console.log(`JanNetra server on port ${port}. Moderation page: http://localhost:${port}/admin`);
}
