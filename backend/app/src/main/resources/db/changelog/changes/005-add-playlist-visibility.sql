BEGIN;

SELECT pg_advisory_xact_lock(hashtext('smartcast.schema'));

ALTER TABLE playlist ADD COLUMN IF NOT EXISTS is_public BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX IF NOT EXISTS idx_playlist_public ON playlist (id DESC) WHERE is_public;

COMMIT;