import { readFileSync } from 'node:fs';
import Database from 'better-sqlite3';

export function openDb(file) {
  const db = new Database(file);
  db.pragma('journal_mode = WAL');
  db.pragma('foreign_keys = ON');
  db.exec(`
  CREATE TABLE IF NOT EXISTS users (
    id TEXT PRIMARY KEY, alias TEXT NOT NULL, refresh_hash TEXT,
    banned INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL);
  CREATE TABLE IF NOT EXISTS media (
    id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    file TEXT NOT NULL, sha256 TEXT NOT NULL, created_at INTEGER NOT NULL);
  CREATE TABLE IF NOT EXISTS reports (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    alias TEXT NOT NULL, city TEXT NOT NULL, category TEXT NOT NULL, when_text TEXT NOT NULL,
    title TEXT NOT NULL, body TEXT NOT NULL, office TEXT, amount TEXT,
    media_id TEXT, evidence_hash TEXT,
    status INTEGER NOT NULL DEFAULT 0, confirmations INTEGER NOT NULL DEFAULT 0,
    comments_open INTEGER NOT NULL DEFAULT 1, official_response TEXT,
    flags INTEGER NOT NULL DEFAULT 0, hidden INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL);
  CREATE INDEX IF NOT EXISTS idx_reports_feed ON reports(hidden, created_at DESC);
  CREATE INDEX IF NOT EXISTS idx_reports_city ON reports(city, created_at DESC);
  CREATE TABLE IF NOT EXISTS confirmations (
    report_id INTEGER NOT NULL REFERENCES reports(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    PRIMARY KEY (report_id, user_id));
  CREATE TABLE IF NOT EXISTS flags (
    report_id INTEGER NOT NULL REFERENCES reports(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    PRIMARY KEY (report_id, user_id));
  CREATE TABLE IF NOT EXISTS comments (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    report_id INTEGER NOT NULL REFERENCES reports(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    alias TEXT NOT NULL, text TEXT NOT NULL, created_at INTEGER NOT NULL);
  CREATE INDEX IF NOT EXISTS idx_comments_report ON comments(report_id, id);
  CREATE TABLE IF NOT EXISTS alerts (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    text TEXT NOT NULL, created_at INTEGER NOT NULL);
  CREATE INDEX IF NOT EXISTS idx_alerts_user ON alerts(user_id, id DESC);
  `);
  // Add columns to databases made by an older version.
  const addColumn = (table, name, def) => {
    if (!db.prepare(`PRAGMA table_info(${table})`).all().some((c) => c.name === name))
      db.exec(`ALTER TABLE ${table} ADD COLUMN ${name} ${def}`);
  };
  addColumn('users', 'prev_refresh_hash', 'TEXT');
  addColumn('reports', 'reviewed', 'INTEGER NOT NULL DEFAULT 0');
  addColumn('reports', 'revision', 'INTEGER NOT NULL DEFAULT 0');
  addColumn('reports', 'review_reason', 'TEXT');
  addColumn('reports', 'appeal', 'INTEGER NOT NULL DEFAULT 0 CHECK (appeal IN (0,1,2))');
  db.exec('CREATE INDEX IF NOT EXISTS reports_appeals ON reports(id DESC) WHERE appeal=1');
  addColumn('reports', 'private_only', `INTEGER NOT NULL DEFAULT 0
    CHECK (private_only=0 OR (private_only=1 AND hidden=1 AND comments_open=0 AND appeal=0))`);
  addColumn('reports', 'request_id', 'TEXT');
  db.pragma('secure_delete = ON');
  db.exec(`
    CREATE UNIQUE INDEX IF NOT EXISTS reports_request ON reports(user_id, request_id);
    CREATE INDEX IF NOT EXISTS media_age ON media(created_at);
    CREATE INDEX IF NOT EXISTS users_refresh ON users(refresh_hash);
    CREATE INDEX IF NOT EXISTS users_previous ON users(prev_refresh_hash);
    CREATE INDEX IF NOT EXISTS reports_author ON reports(user_id);
    CREATE INDEX IF NOT EXISTS reports_media ON reports(media_id);
    CREATE INDEX IF NOT EXISTS reports_visible ON reports(hidden, id DESC);
    CREATE INDEX IF NOT EXISTS reports_top ON reports(hidden, confirmations DESC, id DESC);
    CREATE INDEX IF NOT EXISTS reports_pending ON reports(id DESC) WHERE reviewed=0 OR flags>0;
    CREATE INDEX IF NOT EXISTS media_owner ON media(user_id);
    CREATE INDEX IF NOT EXISTS confirmations_author ON confirmations(user_id);
    CREATE INDEX IF NOT EXISTS flags_author ON flags(user_id);
    CREATE INDEX IF NOT EXISTS comments_author ON comments(user_id);
    CREATE TRIGGER IF NOT EXISTS recount_confirmation AFTER DELETE ON confirmations
      BEGIN UPDATE reports SET confirmations=max(0, confirmations-1) WHERE id=OLD.report_id; END;
    CREATE TRIGGER IF NOT EXISTS recount_flag AFTER DELETE ON flags
      BEGIN UPDATE reports SET flags=max(0, flags-1) WHERE id=OLD.report_id; END;
  `);
  db.exec(readFileSync(new URL('./migrations/005-leads.sql', import.meta.url), 'utf8'));
  return db;
}
