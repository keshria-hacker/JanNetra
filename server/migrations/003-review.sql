ALTER TABLE reports ADD COLUMN review_reason TEXT;
ALTER TABLE reports ADD COLUMN appeal INTEGER NOT NULL DEFAULT 0 CHECK (appeal IN (0,1,2));
CREATE INDEX reports_appeals ON reports(id DESC) WHERE appeal=1;
