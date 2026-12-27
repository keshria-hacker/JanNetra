import { createHash, randomBytes, timingSafeEqual } from 'node:crypto';

const digest = value => createHash('sha256').update(value).digest();
const lifetime = 30 * 60 * 1000;

// Process-local and deliberately short-lived. Restarting the server signs out all desks.
export function adminAccess(key, now = Date.now) {
  const expected = key && digest(key);
  const sessions = new Map();
  const hasKey = req => !!expected && timingSafeEqual(expected, digest(String(req.headers['x-admin-key'] || '')));
  const sessionId = req => digest(String(req.headers['x-admin-session'] || '')).toString('hex');

  function authorized(req) {
    if (!req.headers['x-admin-session']) return hasKey(req);
    const id = sessionId(req);
    if (sessions.get(id) > now()) return true;
    sessions.delete(id);
    return false;
  }

  function register(app) {
    app.post('/admin/session', { config: { rateLimit: { max: 10, timeWindow: '1 minute' } } }, async (req, reply) => {
      // A session cannot issue another session or extend its own deadline.
      if (!hasKey(req)) return reply.code(403).send({ error: 'forbidden' });
      const started = now();
      for (const [id, expiry] of sessions) if (expiry <= started) sessions.delete(id);
      if (sessions.size >= 128) sessions.delete(sessions.keys().next().value);
      const token = randomBytes(32).toString('base64url');
      sessions.set(digest(token).toString('hex'), started + lifetime);
      return { token, lifetime };
    });
    app.delete('/admin/session', async (req, reply) => {
      sessions.delete(sessionId(req));
      return reply.code(204).send();
    });
    app.addHook('onClose', async () => sessions.clear());
  }

  return { register, authorized, hasKey };
}
