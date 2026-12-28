import { createHash, randomUUID } from 'node:crypto';

const digest = text => createHash('sha256').update(text).digest('hex');
const hex = /^[a-f0-9]{64}$/;
const uuid = /^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/;
const host = /^(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}$/;
const categories = ['procurement', 'public-spending', 'public-services', 'other'];
const outcomes = ['documented', 'unconfirmed', 'duplicate', 'unsafe'];
const fields = ['requestId', 'category', 'sourceUrl', 'sourceDate', 'locator', 'observation', 'uncertainty'];

export function configureAgents(env) {
  const sources = new Map();
  if (!env.AGENT_SOURCES) return sources;
  try {
    const list = JSON.parse(env.AGENT_SOURCES);
    if (!Array.isArray(list) || list.length > 50) throw Error();
    const names = new Set();
    for (const entry of list) {
      const { name, digest: key, hosts } = entry;
      if (Object.keys(entry).length !== 3 || typeof name !== 'string' || !/^[a-z][a-z0-9-]{2,39}$/.test(name) ||
          typeof key !== 'string' || !hex.test(key) || names.has(name) || sources.has(key) ||
          [env.ADMIN_KEY, env.JWT_SECRET].some(secret => secret && digest(secret) === key) ||
          !Array.isArray(hosts) || !hosts.length || hosts.length > 20 ||
          hosts.some(h => typeof h !== 'string' || h.length > 253 || !host.test(h))) throw Error();
      sources.set(key, { name, hosts });
      names.add(name);
    }
    return sources;
  } catch {
    throw new Error('Invalid AGENT_SOURCES. Use distinct names, SHA-256 digests and exact source hosts.');
  }
}

// These checks catch common mistakes only. Reviewers still treat all fields as untrusted.
function plain(text, min, max) {
  return text.length >= min && text.length <= max && text === text.trim() &&
    !/[@<>]|\p{C}|\p{Zl}|\p{Zp}|www\.|:\/\/|(?:\p{N}[ .()+-]*){8}/iu.test(text);
}

export function validateLead(body, hosts) {
  if (!body || Object.keys(body).length !== fields.length || fields.some(k => typeof body[k] !== 'string')) return false;
  const { requestId, category, sourceUrl, sourceDate, locator, observation, uncertainty } = body;
  if (!uuid.test(requestId) || !categories.includes(category)) return false;
  if (!/^\d{4}-\d{2}-\d{2}$/.test(sourceDate) || !Number.isFinite(Date.parse(sourceDate)) ||
      new Date(sourceDate).toISOString().slice(0, 10) !== sourceDate || Date.parse(sourceDate) > Date.now()) return false;
  // No fetches, redirects, userinfo, encoded data, parameters, fragments or non-standard ports.
  if (sourceUrl.length > 300 || !/^https:\/\/[a-z0-9.-]+\/[a-z0-9._/-]*$/i.test(sourceUrl) ||
      /\d{8}/.test(sourceUrl) || !URL.canParse(sourceUrl)) return false;
  const url = new URL(sourceUrl);
  if (url.href !== sourceUrl || !host.test(url.hostname) || !hosts.includes(url.hostname)) return false;
  return plain(locator, 3, 100) && plain(observation, 20, 600) && plain(uncertainty, 10, 300);
}

const cutoff = () => Date.now() - 30 * 86400000;
export const purgeLeads = db => db.run('DELETE FROM agent_leads WHERE created_at<=?', cutoff());

export async function registerLeads(app, db, team, sources) {
  await purgeLeads(db);
  const timer = setInterval(() => {
    purgeLeads(db).catch(() => console.warn('Agent inbox cleanup failed. Check database health.'));
  }, 3600000);
  timer.unref();
  app.addHook('preClose', async () => clearInterval(timer));

  function identify(req) {
    const key = req.headers['x-agent-key'];
    return typeof key === 'string' && hex.test(key) ? sources.get(digest(key)) : undefined;
  }

  if (sources.size) app.post('/v1/agent-leads', {
    bodyLimit: 8192,
    config: { rateLimit: { max: 10, timeWindow: '1 hour',
      keyGenerator: req => identify(req)?.name ?? 'ip:' + req.ip } },
    preHandler: async (req, reply) => {
      req.agent = identify(req);
      if (!req.agent) return reply.code(403).send({ error: 'forbidden' });
    },
  }, async (req, reply) => {
    if (!validateLead(req.body, req.agent.hosts)) return reply.code(400).send({ error: 'invalid_lead' });
    const { requestId } = req.body;
    const payload = JSON.stringify(req.body, fields);
    const hash = digest(payload);
    const receipt = randomUUID();
    const result = await db.run(`INSERT INTO agent_leads(id,agent,request_id,fingerprint,payload,created_at)
      VALUES(?,?,?,?,?,?) ON CONFLICT(agent,request_id) DO NOTHING`,
    receipt, req.agent.name, requestId, hash, payload, Date.now());
    if (result.changes) return reply.code(201).send({ receipt });
    const row = await db.get('SELECT id,fingerprint FROM agent_leads WHERE agent=? AND request_id=?', req.agent.name, requestId);
    if (!row || row.fingerprint !== hash) return reply.code(409).send({ error: 'request_conflict' });
    return { receipt: row.id };
  });

  app.get('/admin/leads', team, async (req, reply) => {
    const { stage = 'new', after = '' } = req.query;
    if (!['new', 'checking', 'closed'].includes(stage) || typeof after !== 'string' || (after && !uuid.test(after)))
      return reply.code(400).send({ error: 'bad_filter' });
    const since = cutoff();
    const cursor = after && await db.get('SELECT created_at FROM agent_leads WHERE id=?', after);
    if (after && !cursor) return reply.code(409).send({ error: 'expired_cursor' });
    const counts = { new: 0, checking: 0, closed: 0 };
    for (const row of await db.all('SELECT stage,count(*) n FROM agent_leads WHERE created_at>? GROUP BY stage', since))
      counts[row.stage] = row.n;
    const rows = await db.all(`SELECT id,agent,payload,stage,revision,outcome,created_at FROM agent_leads
      WHERE stage=? AND created_at>? AND (created_at,id)>(?,?) ORDER BY created_at,id LIMIT 21`,
    stage, since, cursor ? cursor.created_at : since, after);
    return { enabled: !!sources.size, counts, next: rows.length > 20 ? rows[19].id : null,
      items: rows.slice(0, 20).map(({ payload, created_at, ...row }) =>
        ({ ...row, received: new Date(created_at).toISOString().slice(0, 10), lead: JSON.parse(payload) })) };
  });

  app.post('/admin/leads/:id', team, async (req, reply) => {
    const { revision, stage, outcome } = req.body || {};
    const closing = stage === 'closed';
    if (!uuid.test(req.params.id) || !Number.isSafeInteger(revision) || revision < 0 ||
        (closing ? !outcomes.includes(outcome) : stage !== 'checking') ||
        Object.keys(req.body).length !== (closing ? 3 : 2))
      return reply.code(400).send({ error: 'bad_review' });
    const result = await db.run(`UPDATE agent_leads SET stage=?,revision=revision+1,outcome=?,
      payload=CASE WHEN ?=1 THEN NULL ELSE payload END
      WHERE id=? AND revision=? AND stage=? AND created_at>?`,
    stage, outcome ?? null, Number(outcome === 'unsafe'), req.params.id, revision, closing ? 'checking' : 'new', cutoff());
    if (!result.changes) return reply.code(409).send({ error: 'stale_review' });
    return { ok: true };
  });
}
