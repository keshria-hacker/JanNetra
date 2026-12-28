-- Shared by PostgreSQL and SQLite. No report, user or media relationship.
CREATE TABLE IF NOT EXISTS agent_leads (
  id TEXT PRIMARY KEY, agent TEXT NOT NULL, request_id TEXT NOT NULL,
  fingerprint TEXT NOT NULL, payload TEXT, created_at BIGINT NOT NULL,
  stage TEXT NOT NULL DEFAULT 'new' CHECK (stage IN ('new','checking','closed')),
  revision INTEGER NOT NULL DEFAULT 0,
  outcome TEXT CHECK (outcome IN ('documented','unconfirmed','duplicate','unsafe')),
  UNIQUE(agent, request_id)
);
CREATE INDEX IF NOT EXISTS lead_queue ON agent_leads(stage,created_at,id);
CREATE INDEX IF NOT EXISTS lead_expiry ON agent_leads(created_at);
