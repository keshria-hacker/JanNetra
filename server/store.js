import { AsyncLocalStorage } from 'node:async_hooks';
import { createHash } from 'node:crypto';
import { readFileSync, readdirSync } from 'node:fs';
import { Mutex } from 'async-mutex';
import pg from 'pg';
import { openDb } from './db.js';

const migrations = new URL('./migrations/', import.meta.url);

async function migrate(client) {
  await client.query('BEGIN');
  try {
    await client.query('SELECT pg_advisory_xact_lock(172923782)');
    await client.query('CREATE SCHEMA IF NOT EXISTS jannetra');
    await client.query('REVOKE ALL ON SCHEMA jannetra FROM PUBLIC');
    await client.query('CREATE TABLE IF NOT EXISTS schema_migrations (name text PRIMARY KEY, checksum text NOT NULL)');
    for (const file of readdirSync(migrations).filter(f => /^\d+-.+\.sql$/.test(f)).sort()) {
      const sql = readFileSync(new URL(file, migrations), 'utf8').replaceAll('\r\n', '\n');
      const checksum = createHash('sha256').update(sql).digest('hex');
      const applied = await client.query('SELECT checksum FROM schema_migrations WHERE name=$1', [file]);
      if (applied.rowCount) {
        if (applied.rows[0].checksum !== checksum) throw new Error('Applied migration changed: ' + file);
        continue;
      }
      await client.query(sql);
      await client.query('INSERT INTO schema_migrations VALUES ($1, $2)', [file, checksum]);
    }
    await client.query('COMMIT');
  } catch (error) {
    await client.query('ROLLBACK');
    throw error;
  }
}

function postgres(env) {
  if (!URL.canParse(env.DATABASE_URL)) throw new Error('Invalid PostgreSQL URL');
  const url = new URL(env.DATABASE_URL);
  if (!['postgres:', 'postgresql:'].includes(url.protocol) || !url.hostname)
    throw new Error('Expected a PostgreSQL connection URL');
  const local = ['127.0.0.1', 'localhost', '[::1]'].includes(url.hostname);
  // URI SSL options must not override certificate verification.
  url.search = '';
  const pool = new pg.Pool({
    connectionString: url.href,
    ssl: local ? false : { rejectUnauthorized: true, ca: env.PG_CA_CERT?.replaceAll('\\n', '\n') },
    max: 4, connectionTimeoutMillis: 5000, idleTimeoutMillis: 30000,
    query_timeout: 15000, allowExitOnIdle: true,
    onConnect: async client => {
      await client.query("SET search_path TO jannetra; SET statement_timeout='12s'; SET idle_in_transaction_session_timeout='45s'");
      // Android consumes integer IDs, counts and epoch milliseconds as JSON numbers.
      client.setTypeParser(20, value => {
        const n = Number(value);
        if (!Number.isSafeInteger(n)) throw new RangeError('Integer outside safe JSON range');
        return n;
      });
    },
  });
  pool.on('error', () => console.warn('Database connection lost. Pool will reconnect.'));
  return pool;
}

// Only application SQL contains placeholders. Values are always driver parameters.
function bind(sql, args) {
  const values = [];
  const text = sql.replace(/\?|@(\w+)/g, (_, name) => {
    values.push(name ? args[0][name] : args[values.length]);
    return '$' + values.length;
  });
  return { text, values };
}

export async function openStore(env) {
  const pool = env.DATABASE_URL ? postgres(env) : null;
  const sqlite = pool ? null : openDb(env.DB_FILE || './jannetra.db');
  const mutex = new Mutex();
  const context = new AsyncLocalStorage();
  if (pool) {
    try {
      const client = await pool.connect();
      try { await migrate(client); } finally { client.release(); }
    } catch (error) {
      await pool.end();
      throw error;
    }
  } else {
    sqlite.exec(readFileSync(new URL('002-cleanup.sql', migrations), 'utf8'));
  }

  async function query(method, sql, args) {
    const tx = context.getStore();
    if (sqlite) {
      const execute = () => sqlite.prepare(sql)[method](...args);
      return tx ? execute() : mutex.runExclusive(execute);
    }
    const result = await (tx || pool).query(bind(sql, args));
    if (method === 'run') return { changes: result.rowCount };
    return method === 'get' ? result.rows[0] : result.rows;
  }

  async function transaction(fn) {
    if (context.getStore()) return fn();
    const execute = async () => {
      const client = pool ? await pool.connect() : sqlite;
      const command = sql => pool ? client.query(sql) : sqlite.exec(sql);
      let broken = false;
      try {
        await command('BEGIN');
        const result = await context.run(client, fn);
        await command('COMMIT');
        return result;
      } catch (error) {
        try { await command('ROLLBACK'); } catch { broken = true; }
        throw error;
      } finally {
        if (pool) client.release(broken);
      }
    };
    return pool ? execute() : mutex.runExclusive(execute);
  }

  return {
    pg: Boolean(pool),
    get: (sql, ...args) => query('get', sql, args),
    all: (sql, ...args) => query('all', sql, args),
    run: (sql, ...args) => query('run', sql, args),
    transaction,
    close: () => pool ? pool.end() : sqlite.close(),
  };
}
