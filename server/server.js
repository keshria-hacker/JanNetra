import Fastify from 'fastify';
import jwt from '@fastify/jwt';
import rateLimit from '@fastify/rate-limit';
import multipart from '@fastify/multipart';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { pathToFileURL, fileURLToPath } from 'node:url';
import { openDb } from './db.js';

export const CITIES = ['Delhi', 'Mumbai', 'Bengaluru', 'Bhopal', 'Kerala', 'Other city'];
export const CATEGORIES = ['Police', 'Traffic', 'Ration (PDS)', 'Government office', 'Hospital', 'School', 'Other'];
const WHEN = ['Just now', 'Today', 'This week'];
const ADJ = ['Quiet', 'Steady', 'Bright', 'Calm', 'Sharp', 'Patient', 'Honest', 'Careful'];
const NOUN = ['Witness', 'Lantern', 'Heron', 'Banyan', 'Compass', 'Monsoon', 'Sparrow', 'Ledger'];
const pick = (a) => a[crypto.randomInt(a.length)];
const makeAlias = () => `${pick(ADJ)} ${pick(NOUN)} ${crypto.randomInt(100, 1000)}`;
const sha = (s) => crypto.createHash('sha256').update(s).digest('hex');

export async function build(env = process.env) {
  if (env.NODE_ENV === 'production') {
    for (const k of ['JWT_SECRET', 'ADMIN_KEY']) {
      if (!env[k] || env[k].length < 24 || env[k].startsWith('change-me'))
        throw new Error(`Set ${k} to a random string of at least 24 characters`);
    }
  }
  const flagThreshold = Number(env.FLAG_THRESHOLD ?? 5);
  const flagMinAgeMs = Number(env.FLAG_MIN_AGE_HOURS ?? 24) * 3600e3;
  const db = openDb(env.DB_FILE || './jannetra.db');
  const uploads = env.UPLOAD_DIR || './uploads';
  fs.mkdirSync(uploads, { recursive: true });
  const adminKey = env.ADMIN_KEY || '';
  // logger is OFF on purpose: no IP addresses or request lines are ever written to disk.
  const app = Fastify({ logger: false, bodyLimit: 64 * 1024, trustProxy: env.TRUST_PROXY === '1' });
  const clients = new Set(); // live SSE connections

  // Accept an empty body with a JSON content type (many clients send that on plain POSTs).
  app.addContentTypeParser('application/json', { parseAs: 'string' }, (req, body, done) => {
    try { done(null, body ? JSON.parse(body) : {}); } catch (e) { e.statusCode = 400; done(e); }
  });
  // Plugins must finish loading before any route is declared, or rate limits are silently skipped.
  await app.register(jwt, { secret: env.JWT_SECRET || 'dev-only-secret', sign: { expiresIn: '15m' } });
  await app.register(multipart, { limits: { fileSize: 5 * 1024 * 1024, files: 1 } });
  await app.register(rateLimit, {
    max: 600, timeWindow: '1 minute',
    keyGenerator: (req) => req.ip, // held in memory only. Never key on a header the caller controls.
  });

  const alert = (userId, text) =>
    db.prepare('INSERT INTO alerts(user_id,text,created_at) VALUES (?,?,?)').run(userId, text, Date.now());
  const push = (event, data) => {
    const msg = `event: ${event}\ndata: ${JSON.stringify(data)}\n\n`;
    for (const c of clients) c.write(msg);
  };
  const tokens = (id) => ({
    accessToken: app.jwt.sign({ sub: id }),
    refreshToken: crypto.randomBytes(32).toString('base64url'),
  });
  const issue = (user, presentedHash = null) => {
    const t = tokens(user.id);
    // The token just used stays valid until the new one is used, so a lost response does not lose the account.
    db.prepare('UPDATE users SET refresh_hash=?, prev_refresh_hash=? WHERE id=?').run(sha(t.refreshToken), presentedHash, user.id);
    return { userId: user.id, alias: user.alias, ...t };
  };

  app.decorate('auth', async (req, reply) => {
    try {
      await req.jwtVerify();
      const u = db.prepare('SELECT id, alias, banned FROM users WHERE id=?').get(req.user.sub);
      if (!u) return reply.code(401).send({ error: 'unauthorized' });
      if (u.banned) return reply.code(403).send({ error: 'banned' }); // 403 so the app does not make a new account
      req.me = u;
    } catch { return reply.code(401).send({ error: 'unauthorized' }); }
  });
  const isAdmin = (req) => !!adminKey && crypto.timingSafeEqual(
    Buffer.from(sha(String(req.headers['x-admin-key'] || ''))), Buffer.from(sha(adminKey)));
  const admin = async (req, reply) => {
    if (!isAdmin(req)) return reply.code(403).send({ error: 'forbidden' });
  };
  // Per-person limits run after auth, so people behind one mobile-network IP do not block each other.
  const perUser = (max) => ({ max, timeWindow: '1 hour', hook: 'preHandler', keyGenerator: (req) => req.me?.id || req.ip });
  const A = { preHandler: app.auth };

  const view = (r, me) => ({
    id: r.id, alias: r.alias, city: r.city, category: r.category, whenText: r.when_text,
    title: r.title, body: r.body, status: r.status, confirmations: r.confirmations,
    commentCount: r.comment_count ?? 0, office: r.office, amount: r.amount,
    photoUrl: r.media_id ? `/media/${r.media_id}.jpg` : null, evidenceHash: r.evidence_hash,
    mine: r.user_id === me, commentsOpen: !!r.comments_open, officialResponse: r.official_response,
    confirmedByMe: !!r.confirmed_by_me, createdAt: r.created_at,
  });

  // ---------- auth ----------
  app.post('/v1/auth/anonymous', { config: { rateLimit: { max: Number(env.SIGNUPS_PER_HOUR || 30), timeWindow: '1 hour' } } }, async (req, reply) => {
    // Hook for Play Integrity: verify req.headers['x-integrity-token'] here before creating the account.
    const user = { id: crypto.randomUUID(), alias: makeAlias() };
    db.prepare('INSERT INTO users(id,alias,created_at) VALUES (?,?,?)').run(user.id, user.alias, Date.now());
    return reply.code(201).send(issue(user));
  });
  app.post('/v1/auth/refresh', async (req, reply) => {
    const t = req.body?.refreshToken;
    const h = typeof t === 'string' ? sha(t) : null;
    const u = h && db.prepare('SELECT id,alias,banned FROM users WHERE refresh_hash=? OR prev_refresh_hash=?').get(h, h);
    if (!u) return reply.code(401).send({ error: 'unauthorized' });
    if (u.banned) return reply.code(403).send({ error: 'banned' });
    return issue(u, h); // refresh tokens rotate on every use
  });

  // ---------- me ----------
  const removePhotos = (userId) => {
    for (const f of db.prepare('SELECT file FROM media WHERE user_id=?').all(userId))
      fs.rmSync(path.join(uploads, f.file), { force: true });
    db.prepare('DELETE FROM media WHERE user_id=?').run(userId);
  };

  app.get('/v1/me', A, async (req) => {
    const id = req.me.id;
    const reports = db.prepare('SELECT COUNT(*) n FROM reports WHERE user_id=?').get(id).n;
    const confirmed = db.prepare('SELECT COUNT(*) n FROM confirmations WHERE user_id=?').get(id).n;
    return { userId: id, alias: req.me.alias, reports, confirmed, trusted: reports >= 2 || confirmed >= 5 };
  });
  app.post('/v1/me/alias', A, async (req) => {
    const alias = makeAlias(); // old posts keep the old name, so they cannot be linked to the new one
    db.prepare('UPDATE users SET alias=? WHERE id=?').run(alias, req.me.id);
    return { alias };
  });
  app.delete('/v1/me/reports', A, async (req, reply) => {
    db.prepare('DELETE FROM reports WHERE user_id=?').run(req.me.id);
    removePhotos(req.me.id);
    return reply.code(204).send();
  });
  app.delete('/v1/me', A, async (req, reply) => {
    removePhotos(req.me.id);
    db.prepare('DELETE FROM users WHERE id=?').run(req.me.id); // cascades to everything they own
    return reply.code(204).send();
  });
  app.get('/v1/alerts', A, async (req) =>
    db.prepare('SELECT text, created_at createdAt FROM alerts WHERE user_id=? ORDER BY id DESC LIMIT 50').all(req.me.id));

  // ---------- media ----------
  app.post('/v1/media', A, async (req, reply) => {
    const part = await req.file();
    if (!part || part.mimetype !== 'image/jpeg') return reply.code(415).send({ error: 'jpeg_only' });
    const buf = await part.toBuffer();
    if (buf[0] !== 0xff || buf[1] !== 0xd8) return reply.code(415).send({ error: 'jpeg_only' });
    const id = crypto.randomUUID();
    fs.writeFileSync(path.join(uploads, `${id}.jpg`), buf);
    const hash = crypto.createHash('sha256').update(buf).digest('hex');
    db.prepare('INSERT INTO media(id,user_id,file,sha256,created_at) VALUES (?,?,?,?,?)')
      .run(id, req.me.id, `${id}.jpg`, hash, Date.now());
    return reply.code(201).send({ mediaId: id, sha256: hash });
  });
  app.get('/media/:file', async (req, reply) => {
    const f = req.params.file;
    if (!/^[0-9a-f-]{36}\.jpg$/.test(f) || !fs.existsSync(path.join(uploads, f))) return reply.code(404).send();
    const owner = db.prepare('SELECT hidden FROM reports WHERE media_id=?').get(f.slice(0, -4));
    if (owner?.hidden && !isAdmin(req)) return reply.code(404).send(); // taken-down photos stop being served
    return reply.type('image/jpeg').header('cache-control', 'private, max-age=300').send(fs.createReadStream(path.join(uploads, f)));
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
    const rows = db.prepare(`${baseSelect} WHERE ${where.join(' AND ')} ORDER BY ${order} LIMIT ${lim + 1}`).all(p);
    const items = rows.slice(0, lim).map((r) => view(r, req.me.id));
    return { items, nextCursor: rows.length > lim && sort === 'new' ? items[items.length - 1].id : null };
  });

  app.get('/v1/reports/:id', A, async (req, reply) => {
    const r = db.prepare(`${baseSelect} WHERE r.id=@id AND r.hidden=0`).get({ id: req.params.id, me: req.me.id });
    return r ? view(r, req.me.id) : reply.code(404).send({ error: 'not_found' });
  });

  app.post('/v1/reports', { ...A, config: { rateLimit: perUser(Number(env.REPORTS_PER_HOUR || 10)) } }, async (req, reply) => {
    const b = req.body || {};
    const body = String(b.body || '').trim();
    if (body.length < 20 || body.length > 500) return reply.code(400).send({ error: 'body_length' });
    if (!CITIES.includes(b.city) || !CATEGORIES.includes(b.category) || !WHEN.includes(b.whenText))
      return reply.code(400).send({ error: 'bad_field' });
    let mediaId = null;
    if (b.mediaId) {
      const m = db.prepare('SELECT id FROM media WHERE id=? AND user_id=?').get(b.mediaId, req.me.id);
      if (!m) return reply.code(400).send({ error: 'bad_media' });
      mediaId = m.id;
    }
    const title = body.split(/[.!?\n]/)[0].trim().slice(0, 90) || body.slice(0, 90);
    const amount = /^\d{1,9}$/.test(b.amount || '') ? b.amount : null;
    const info = db.prepare(`INSERT INTO reports(user_id,alias,city,category,when_text,title,body,office,amount,media_id,evidence_hash,comments_open,created_at)
      VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)`).run(req.me.id, req.me.alias, b.city, b.category, b.whenText, title, body,
      b.office ? String(b.office).slice(0, 80) : null, amount, mediaId,
      /^[0-9a-f]{64}$/.test(b.evidenceHash || '') ? b.evidenceHash : null, b.commentsOpen === false ? 0 : 1, Date.now());
    alert(req.me.id, 'Your report is in review. People nearby will confirm it.');
    const r = db.prepare(`${baseSelect} WHERE r.id=@id`).get({ id: info.lastInsertRowid, me: req.me.id });
    push('report', { id: r.id, city: r.city });
    return reply.code(201).send(view(r, req.me.id));
  });

  app.post('/v1/reports/:id/confirm', A, async (req, reply) => {
    const r = db.prepare('SELECT id,user_id,confirmations FROM reports WHERE id=? AND hidden=0').get(req.params.id);
    if (!r) return reply.code(404).send({ error: 'not_found' });
    if (r.user_id === req.me.id) return reply.code(403).send({ error: 'own_report' });
    const ins = db.prepare('INSERT OR IGNORE INTO confirmations(report_id,user_id) VALUES (?,?)').run(r.id, req.me.id);
    if (ins.changes) {
      db.prepare('UPDATE reports SET confirmations=confirmations+1 WHERE id=?').run(r.id);
      const n = r.confirmations + 1;
      if (n % 10 === 0) alert(r.user_id, `${n} people confirmed your report.`);
      push('confirm', { id: r.id, confirmations: n });
    }
    return { confirmations: db.prepare('SELECT confirmations c FROM reports WHERE id=?').get(r.id).c };
  });

  app.get('/v1/reports/:id/comments', A, async (req, reply) => {
    if (!db.prepare('SELECT 1 FROM reports WHERE id=? AND hidden=0').get(req.params.id)) return reply.code(404).send({ error: 'not_found' });
    return db.prepare('SELECT id, alias, text, created_at createdAt FROM comments WHERE report_id=? ORDER BY id LIMIT 200').all(req.params.id);
  });

  app.post('/v1/reports/:id/comments', { ...A, config: { rateLimit: perUser(30) } }, async (req, reply) => {
    const r = db.prepare('SELECT id,user_id,comments_open FROM reports WHERE id=? AND hidden=0').get(req.params.id);
    if (!r) return reply.code(404).send({ error: 'not_found' });
    if (!r.comments_open) return reply.code(403).send({ error: 'comments_off' });
    const text = String(req.body?.text || '').trim();
    if (!text || text.length > 300) return reply.code(400).send({ error: 'text_length' });
    const info = db.prepare('INSERT INTO comments(report_id,user_id,alias,text,created_at) VALUES (?,?,?,?,?)')
      .run(r.id, req.me.id, req.me.alias, text, Date.now());
    if (r.user_id !== req.me.id) alert(r.user_id, `${req.me.alias} commented on your report.`);
    return reply.code(201).send({ id: info.lastInsertRowid, alias: req.me.alias, text, createdAt: Date.now() });
  });

  app.post('/v1/reports/:id/flag', A, async (req, reply) => {
    const r = db.prepare('SELECT id FROM reports WHERE id=?').get(req.params.id);
    if (!r) return reply.code(404).send({ error: 'not_found' });
    const ins = db.prepare('INSERT OR IGNORE INTO flags(report_id,user_id) VALUES (?,?)').run(r.id, req.me.id);
    if (ins.changes) {
      db.prepare('UPDATE reports SET flags=flags+1 WHERE id=?').run(r.id);
      // Only flags from accounts older than the minimum age count, so new throwaway accounts cannot silence a report.
      // A report a moderator has already reviewed is never hidden automatically.
      db.prepare(`UPDATE reports SET hidden=1 WHERE id=@id AND reviewed=0 AND (SELECT COUNT(*) FROM flags f
        JOIN users u ON u.id=f.user_id WHERE f.report_id=@id AND u.created_at<=@cut) >= @min`)
        .run({ id: r.id, cut: Date.now() - flagMinAgeMs, min: flagThreshold });
    }
    return reply.code(204).send();
  });

  app.get('/v1/stats', A, async () => ({
    total: db.prepare('SELECT COUNT(*) n FROM reports WHERE hidden=0').get().n,
    verified: db.prepare('SELECT COUNT(*) n FROM reports WHERE hidden=0 AND status>=1').get().n,
    actionTaken: db.prepare('SELECT COUNT(*) n FROM reports WHERE hidden=0 AND status=3').get().n,
    cities: db.prepare('SELECT city name, COUNT(*) n FROM reports WHERE hidden=0 GROUP BY city ORDER BY n DESC').all(),
    categories: db.prepare('SELECT category name, COUNT(*) n FROM reports WHERE hidden=0 GROUP BY category ORDER BY n DESC').all(),
    offices: db.prepare("SELECT office name, COUNT(*) n FROM reports WHERE hidden=0 AND office IS NOT NULL GROUP BY office ORDER BY n DESC LIMIT 10").all(),
  }));

  // Live updates: the app can keep this open and refresh the feed when it hears an event.
  app.get('/v1/stream', A, (req, reply) => {
    reply.hijack();
    reply.raw.writeHead(200, { 'content-type': 'text/event-stream', 'cache-control': 'no-cache', connection: 'keep-alive' });
    reply.raw.write('retry: 5000\n\n');
    clients.add(reply.raw);
    const beat = setInterval(() => reply.raw.write(': ping\n\n'), 25000);
    req.raw.on('close', () => { clearInterval(beat); clients.delete(reply.raw); });
  });

  // ---------- moderation (your team) ----------
  const adminPage = fs.readFileSync(fileURLToPath(new URL('./public/admin.html', import.meta.url)), 'utf8');
  app.get('/admin', async (req, reply) => reply.type('text/html; charset=utf-8')
    .header('content-security-policy', "default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src blob:; frame-ancestors 'none'")
    .send(adminPage));
  app.get('/admin/queue', { preHandler: admin }, async () =>
    db.prepare(`SELECT id, user_id userId, alias, city, category, title, body, office, amount, status, confirmations, flags, hidden, reviewed,
      official_response officialResponse, evidence_hash evidenceHash, media_id mediaId, created_at createdAt
      FROM reports WHERE hidden=1 OR status<3 OR flags>0 ORDER BY reviewed, flags DESC, id DESC LIMIT 200`).all()
      .map(({ mediaId, ...r }) => ({ ...r, photoUrl: mediaId ? `/media/${mediaId}.jpg` : null })));
  app.post('/admin/reports/:id', { preHandler: admin }, async (req, reply) => {
    const r = db.prepare('SELECT id,user_id FROM reports WHERE id=?').get(req.params.id);
    if (!r) return reply.code(404).send({ error: 'not_found' });
    const { status, hidden, officialResponse } = req.body || {};
    db.prepare('UPDATE reports SET reviewed=1 WHERE id=?').run(r.id);
    if (Number.isInteger(status) && status >= 0 && status <= 3) {
      db.prepare('UPDATE reports SET status=? WHERE id=?').run(status, r.id);
      alert(r.user_id, ['Your report is in review.', 'Your report was verified.', 'Your report was sent to the authority.', 'Action was taken on your report.'][status]);
    }
    if (hidden === 0 || hidden === 1) db.prepare('UPDATE reports SET hidden=?, flags=CASE WHEN ?=0 THEN 0 ELSE flags END WHERE id=?').run(hidden, hidden, r.id);
    if (typeof officialResponse === 'string') db.prepare('UPDATE reports SET official_response=? WHERE id=?').run(officialResponse.slice(0, 500) || null, r.id);
    return { ok: true };
  });
  app.post('/admin/users/:id/ban', { preHandler: admin }, async (req) => {
    db.prepare('UPDATE users SET banned=1 WHERE id=?').run(req.params.id);
    db.prepare('UPDATE reports SET hidden=1 WHERE user_id=?').run(req.params.id);
    return { ok: true };
  });

  app.get('/health', async () => ({ ok: true }));
  app.addHook('onClose', async () => { for (const c of clients) c.end(); db.close(); });
  return app;
}

// pathToFileURL makes this work on Windows and in folders with spaces.
if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const app = await build();
  const port = Number(process.env.PORT || 8787);
  await app.listen({ port, host: process.env.HOST || '0.0.0.0' });
  console.log(`JanNetra server on port ${port}. Moderation page: http://localhost:${port}/admin`);
}
