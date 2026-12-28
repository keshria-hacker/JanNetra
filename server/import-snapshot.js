// Only run against a trusted offline snapshot with a dedicated, empty destination.
import Database from 'better-sqlite3';
import { createHash } from 'node:crypto';
import { pathToFileURL } from 'node:url';
import { openStore } from './store.js';
import { photoStore } from './photos.js';

const tables = ['users', 'media', 'reports', 'comments', 'alerts', 'confirmations', 'flags', 'agent_leads'];
const digest = bytes => createHash('sha256').update(bytes).digest('hex');

export async function importSnapshot(sourcePath, sourcePhotos, db, destination) {
  if (!db.pg) throw new Error('Expected PostgreSQL destination');
  const sqlite = new Database(sourcePath, { readonly: true, fileMustExist: true });
  try {
    sqlite.exec('BEGIN');
    if (sqlite.pragma('integrity_check', { simple: true }) !== 'ok' || sqlite.pragma('foreign_key_check').length)
      throw new Error('Snapshot failed integrity checks');
    if (sqlite.prepare('SELECT 1 FROM reports r LEFT JOIN media m ON m.id=r.media_id WHERE r.media_id IS NOT NULL AND m.id IS NULL').get())
      throw new Error('Missing photo reference');

    const assertEmpty = async () => {
      for (const table of [...tables, 'photo_cleanup']) {
        if (await db.get('SELECT 1 FROM ' + table + ' LIMIT 1')) throw new Error('Destination must be empty');
      }
    };
    await assertEmpty();
    await destination.check();
    // Copy before taking SQL locks. A retry may reuse a prior upload only after
    // comparing the stored bytes. Never replace a different object.
    for (const { file, sha256 } of sqlite.prepare('SELECT file,sha256 FROM media').iterate()) {
      const bytes = await sourcePhotos.get(file);
      if (!bytes || digest(bytes) !== sha256) throw new Error('Source photo missing or damaged');
      try { await destination.put(file, bytes); }
      catch (error) {
        if (!error.duplicate) throw error;
      }
      const copy = await destination.get(file);
      if (!copy || digest(copy) !== sha256) throw new Error('Destination photo verification failed');
    }
    return await db.transaction(async () => {
      await db.run('LOCK TABLE ' + tables.join(',') + ',photo_cleanup IN ACCESS EXCLUSIVE MODE');
      await assertEmpty();
      const counts = {};
      for (const table of tables) {
        const allowed = await db.all("SELECT column_name FROM information_schema.columns WHERE table_schema='jannetra' AND table_name=?", table);
        const cols = sqlite.pragma('table_info(' + table + ')').map(row => row.name);
        if (!cols.length && table === 'agent_leads') continue; // Older snapshots
        if (!cols.length || cols.some(name => !allowed.some(c => c.column_name === name)))
          throw new Error('Unsupported source columns in ' + table);
        const sql = 'INSERT INTO ' + table + '(' + cols.join(',') + ') VALUES (' + cols.map(() => '?').join(',') + ')';
        counts[table] = 0;
        for (const row of sqlite.prepare('SELECT * FROM ' + table).iterate()) {
          await db.run(sql, ...cols.map(name => row[name]));
          counts[table]++;
        }
        if ((await db.get('SELECT count(*) n FROM ' + table)).n !== counts[table])
          throw new Error('Imported row count mismatch');
      }
      for (const table of ['reports', 'comments', 'alerts']) {
        const seq = sqlite.prepare('SELECT seq FROM sqlite_sequence WHERE name=?').get(table);
        const row = await db.get('SELECT max(id) AS highest FROM ' + table);
        const next = Math.max(seq?.seq || 0, row.highest || 0) + 1;
        await db.run('ALTER TABLE ' + table + ' ALTER COLUMN id RESTART WITH ' + next);
      }
      return counts;
    });
  } finally {
    sqlite.close();
  }
}

async function main() {
  const [source, uploads] = process.argv.slice(2);
  const env = process.env;
  if (!source || !uploads || !env.DATABASE_URL || !env.SUPABASE_URL)
    throw new Error('Supply snapshot DB, uploads directory and cloud environment');
  const db = await openStore(env);
  try {
    const result = await importSnapshot(source, photoStore({ UPLOAD_DIR: uploads }), db, photoStore(env));
    console.log('Verified and imported row counts', result);
  } finally {
    await db.close();
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  main().catch(() => {
    console.error('Import failed. Keep the snapshot. Check database, private bucket, hashes and empty destination before retrying.');
    process.exitCode = 1;
  });
}
