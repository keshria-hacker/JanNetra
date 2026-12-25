// Windows entry point. Only built-in modules are available before the first npm ci.
import { spawn, spawnSync } from 'node:child_process';
import { createHash, randomBytes } from 'node:crypto';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { parseEnv } from 'node:util';

process.chdir(fileURLToPath(new URL('.', import.meta.url)));
process.umask(0o077);
const windows = process.platform === 'win32';
const read = path => readFileSync(path, 'utf8');

function install() {
  const marker = 'node_modules/.jannetra-install';
  const fingerprint = createHash('sha256')
    .update(read('package.json')).update(read('package-lock.json'))
    .update([process.platform, process.arch, process.versions.modules].join(':')).digest('hex');
  if (existsSync(marker) && read(marker) === fingerprint) {
    const check = spawnSync(process.execPath, ['--input-type=module', '-e',
      "import './server.js'; import { openDb } from './db.js'; openDb(':memory:').close()"]);
    if (check.status === 0) return;
  }
  console.log('Installing locked dependencies. The first run needs internet access.');
  const result = spawnSync('npm ci --no-fund --no-audit', { shell: true, stdio: 'inherit' });
  if (result.status !== 0) throw new Error('Dependency installation failed. Check npm output above.');
  writeFileSync(marker, fingerprint);
}

function configuration() {
  const fresh = !existsSync('.env');
  let text = read(fresh ? '.env.example' : '.env');
  // Only replace the two exact template lines. Never rotate an existing custom key.
  for (const name of ['ADMIN_KEY', 'JWT_SECRET']) {
    const line = read('.env.example').split(/\r?\n/).find(s => s.startsWith(name + '='));
    if (parseEnv(text)[name] === parseEnv(line)[name]) {
      text = text.split(/(?<=\n)/).map(s => s.trimEnd() === line
        ? s.replace(line, name + '=' + randomBytes(32).toString('hex')) : s).join('');
    }
  }
  const env = parseEnv(text);
  const keys = [env.ADMIN_KEY, env.JWT_SECRET];
  if (keys.some(k => !k || k.trim().length < 24 || k.startsWith('change-me')) || keys[0] === keys[1])
    throw new Error('Set distinct random ADMIN_KEY and JWT_SECRET values in server/.env (24+ characters each).');
  const port = Number(env.PORT || 8787);
  if (!Number.isInteger(port) || port < 1 || port > 65535)
    throw new Error('Set PORT in server/.env to a number between 1 and 65535.');
  if (fresh) writeFileSync('.env', text, { flag: 'wx' });
  else if (text !== read('.env')) writeFileSync('.env', text);
  return { env, port };
}

async function main() {
  install();
  const { env, port } = configuration();
  const { build } = await import('./server.js');
  // This launcher is for local use only, even if an old .env allowed LAN access.
  const app = await build({ ...env, TRUST_PROXY: '0' });
  const address = 'http://127.0.0.1:' + port;
  try {
    await app.listen({ host: '127.0.0.1', port });
    for (const path of ['/health', '/admin', '/admin/queue']) {
      const response = await fetch(address + path, {
        headers: path === '/admin/queue' ? { 'x-admin-key': env.ADMIN_KEY } : {},
        signal: AbortSignal.timeout(5000), redirect: 'error',
      });
      if (!response.ok || (path === '/health' && !(await response.json()).ok))
        throw new Error('Startup check failed for ' + path);
      if (path !== '/health') await response.body.cancel();
    }
  } catch (error) {
    await app.close();
    throw error;
  }
  const url = address + '/admin';
  console.log('JanNetra is ready. Admin panel: ' + url);
  console.log('For sign-in, copy only ADMIN_KEY from server/.env. Keep this file private.');
  console.log('Leave this window open. Press Ctrl+C to stop.');
  if (windows) {
    const browser = spawn('explorer.exe', [url], { detached: true, stdio: 'ignore' });
    browser.on('error', () => console.log('Open the admin URL above in your browser.'));
    browser.unref();
  }
  for (const signal of ['SIGINT', 'SIGTERM']) process.once(signal, () => app.close());
}

main().catch(error => {
  console.error(error.code === 'EADDRINUSE'
    ? 'Port already in use. Stop the other server or change PORT in server/.env.'
    : error.message);
  process.exitCode = 1;
});
