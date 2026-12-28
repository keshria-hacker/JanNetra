ALTER TABLE reports ADD COLUMN private_only INTEGER NOT NULL DEFAULT 0
  CHECK (private_only=0 OR (private_only=1 AND hidden=1 AND comments_open=0 AND appeal=0));
