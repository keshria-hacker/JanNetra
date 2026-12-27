import fs from 'node:fs/promises';
import path from 'node:path';

function checked(file) {
  if (!/^[0-9a-f-]{36}\.jpg$/.test(file)) throw new Error('Invalid photo filename');
  return file;
}

export function photoStore(env, send = fetch) {
  const folder = env.UPLOAD_DIR || './uploads';
  const bucket = env.SUPABASE_BUCKET || 'jannetra';
  const key = env.SUPABASE_SERVICE_ROLE_KEY;
  const origin = env.SUPABASE_URL?.replace(/\/$/, '');
  if (!origin && !key && !env.SUPABASE_BUCKET) {
    if (env.DATABASE_URL && env.NODE_ENV === 'production')
      throw new Error('Production PostgreSQL requires private object storage');
    const local = file => path.join(folder, checked(file));
    return {
      async check() {
        await fs.mkdir(folder, { recursive: true, mode: 0o700 });
        await fs.access(folder, fs.constants.R_OK | fs.constants.W_OK);
      },
      put: (file, bytes) => fs.writeFile(local(file), bytes, { flag: 'wx', mode: 0o600 }),
      get: file => fs.readFile(local(file)).catch(e => {
        if (e.code !== 'ENOENT') throw e;
        return null;
      }),
      remove: file => fs.rm(local(file), { force: true }),
    };
  }
  if (!/^https:\/\/[a-z0-9-]+\.supabase\.co$/.test(origin) || !key || !/^[a-z0-9-]+$/.test(bucket))
    throw new Error('Invalid Supabase configuration');
  if (!env.DATABASE_URL) throw new Error('Private storage requires DATABASE_URL');

  async function request(route, method = 'GET', body, type = 'application/json') {
    const response = await send(origin + '/storage/v1/' + route, {
      method, body, redirect: 'error', signal: AbortSignal.timeout(8000),
      headers: { apikey: key, 'content-type': type,
        ...(key.startsWith('sb_secret_') ? {} : { authorization: 'Bearer ' + key }) },
    });
    if (!response.ok) {
      const detail = await response.json().catch(() => ({}));
      const duplicate = method === 'POST' && (response.status === 409 || detail.error === 'Duplicate' || detail.code === 'KeyAlreadyExists');
      throw Object.assign(new Error('Photo service unavailable'), { statusCode: 503, duplicate });
    }
    return response;
  }

  async function check() {
    const info = await (await request('bucket/' + bucket)).json();
    if (info.public !== false || info.id !== bucket) throw new Error('A private photo bucket is required');
  }
  return {
    check,
    async put(file, bytes) {
      await check();
      const result = await request('object/' + bucket + '/' + checked(file), 'POST', bytes, 'image/jpeg');
      await result.body?.cancel();
    },
    async get(file) {
      const result = await request('object/authenticated/' + bucket + '/' + checked(file));
      return Buffer.from(await result.arrayBuffer());
    },
    async remove(file) {
      const result = await request('object/' + bucket, 'DELETE', JSON.stringify({ prefixes: [checked(file)] }));
      await result.body?.cancel();
    },
  };
}
