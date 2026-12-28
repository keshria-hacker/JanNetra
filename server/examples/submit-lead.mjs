// A trusted operator supplies the destination and credentials outside the model.
import { readFile } from 'node:fs/promises';
import { validateLead } from '../leads.js';

async function main() {
  const [file, mode, ...extra] = process.argv.slice(2);
  if (!file || extra.length || (mode !== undefined && mode !== '--send'))
    throw Error('Usage: node examples/submit-lead.mjs file.json [--send]');
  const lead = JSON.parse(await readFile(file, 'utf8'));
  const host = process.env.JANNETRA_SOURCE_HOST || 'example.org';
  if (!validateLead(lead, [host])) throw Error('Check fields and JANNETRA_SOURCE_HOST.');
  if (!mode) return console.log('Format checked locally. No data sent. Review the source and remove identifying details.');
  const key = process.env.JANNETRA_AGENT_KEY;
  const origin = process.env.JANNETRA_ORIGIN;
  if (!/^[0-9a-f]{64}$/.test(key || '') || !URL.canParse(origin)) throw Error('Missing operator configuration.');
  const url = new URL(origin);
  if (origin !== url.origin || (url.protocol !== 'https:' &&
      !(url.protocol === 'http:' && ['localhost', '127.0.0.1', '[::1]'].includes(url.hostname))))
    throw Error('Use an HTTPS origin or local test server without a trailing slash.');
  const response = await fetch(new URL('/v1/agent-leads', url), {
    method: 'POST', headers: { 'content-type': 'application/json', 'x-agent-key': key },
    body: JSON.stringify(lead), redirect: 'error', signal: AbortSignal.timeout(30000),
  });
  if (![200, 201].includes(response.status)) throw Error('Server returned HTTP ' + response.status);
  const { receipt } = await response.json();
  if (typeof receipt !== 'string' || !/^[a-f0-9-]{36}$/.test(receipt)) throw Error('Invalid receipt.');
  console.log('Private inbox receipt:', receipt);
}

main().catch(error => {
  console.error(error.constructor === Error ? error.message : 'Could not complete submission. Check the file and server.');
  process.exitCode = 1;
});
