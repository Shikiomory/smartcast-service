BEGIN;

SELECT pg_advisory_xact_lock(hashtext('smartcast.schema'));

CREATE OR REPLACE VIEW catalog_search_document AS
SELECT 'TITLE' AS result_type, id AS entity_id, title AS name
FROM material
WHERE status = 'PUBLISHED'
UNION ALL
SELECT 'AUTHOR', author.id, author.display_name
FROM app_user author
WHERE EXISTS (SELECT 1 FROM material WHERE status = 'PUBLISHED' AND author_id = author.id)
UNION ALL
SELECT 'GENRE', id, name
FROM category;

CREATE TABLE IF NOT EXISTS catalog_search_pending (
    result_type TEXT NOT NULL CHECK (result_type IN ('TITLE', 'AUTHOR', 'GENRE')),
    entity_id BIGINT NOT NULL,
    queued_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (result_type, entity_id)
);

CREATE TABLE IF NOT EXISTS catalog_search_seed (
    index_uuid TEXT PRIMARY KEY
);

CREATE INDEX IF NOT EXISTS idx_catalog_search_pending_order
    ON catalog_search_pending (queued_at, result_type, entity_id);

-- Update even an existing queue entry so a concurrent consumer cannot lose this change.
CREATE OR REPLACE FUNCTION queue_catalog_search(kind TEXT, target_id BIGINT) RETURNS VOID
LANGUAGE SQL AS '
    INSERT INTO catalog_search_pending (result_type, entity_id)
    VALUES (kind, target_id)
    ON CONFLICT (result_type, entity_id) DO UPDATE SET queued_at = catalog_search_pending.queued_at
';

-- Quoted bodies keep the SQL compatible with Spring's schema script separator.
CREATE OR REPLACE FUNCTION queue_material_catalog_search() RETURNS TRIGGER
LANGUAGE plpgsql AS '
BEGIN
    IF TG_OP = ''UPDATE'' AND OLD.status = NEW.status
        AND OLD.title = NEW.title AND OLD.author_id = NEW.author_id THEN
        RETURN NULL;
    END IF;
    IF TG_OP <> ''INSERT'' AND OLD.status = ''PUBLISHED'' THEN
        PERFORM queue_catalog_search(''TITLE'', OLD.id);
        PERFORM queue_catalog_search(''AUTHOR'', OLD.author_id);
    END IF;
    IF TG_OP <> ''DELETE'' AND NEW.status = ''PUBLISHED'' THEN
        PERFORM queue_catalog_search(''TITLE'', NEW.id);
        PERFORM queue_catalog_search(''AUTHOR'', NEW.author_id);
    END IF;
    RETURN NULL;
END;
';

CREATE OR REPLACE FUNCTION queue_genre_catalog_search() RETURNS TRIGGER
LANGUAGE plpgsql AS '
BEGIN
    PERFORM queue_catalog_search(''GENRE'', CASE WHEN TG_OP = ''DELETE'' THEN OLD.id ELSE NEW.id END);
    RETURN NULL;
END;
';

CREATE OR REPLACE FUNCTION queue_author_catalog_search() RETURNS TRIGGER
LANGUAGE plpgsql AS '
BEGIN
    PERFORM queue_catalog_search(''AUTHOR'', NEW.id);
    RETURN NULL;
END;
';

CREATE OR REPLACE TRIGGER catalog_search_material
AFTER INSERT OR DELETE OR UPDATE OF status, title, author_id ON material
FOR EACH ROW EXECUTE FUNCTION queue_material_catalog_search();

CREATE OR REPLACE TRIGGER catalog_search_genre
AFTER INSERT OR DELETE OR UPDATE OF name ON category
FOR EACH ROW EXECUTE FUNCTION queue_genre_catalog_search();

CREATE OR REPLACE TRIGGER catalog_search_author
AFTER UPDATE OF display_name ON app_user
FOR EACH ROW WHEN (OLD.display_name IS DISTINCT FROM NEW.display_name)
EXECUTE FUNCTION queue_author_catalog_search();

COMMIT;
