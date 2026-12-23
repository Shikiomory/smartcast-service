BEGIN;

SELECT pg_advisory_xact_lock(hashtext('smartcast.schema'));

-- Добавляем TAG в список допустимых типов поисковых результатов.
ALTER TABLE catalog_search_pending
DROP CONSTRAINT IF EXISTS catalog_search_pending_result_type_check;

ALTER TABLE catalog_search_pending
DROP CONSTRAINT IF EXISTS ck_catalog_search_pending_result_type;

ALTER TABLE catalog_search_pending
    ADD CONSTRAINT ck_catalog_search_pending_result_type
        CHECK (result_type IN ('TITLE', 'AUTHOR', 'GENRE', 'TAG'));

-- В поиске доступны только теги опубликованных материалов.
CREATE OR REPLACE VIEW catalog_search_document AS
SELECT 'TITLE' AS result_type, id AS entity_id, title AS name
FROM material
WHERE status = 'PUBLISHED'

UNION ALL

SELECT 'AUTHOR', author.id, author.display_name
FROM app_user author
WHERE EXISTS (
    SELECT 1
    FROM material
    WHERE status = 'PUBLISHED'
      AND author_id = author.id
)

UNION ALL

SELECT 'GENRE', id, name
FROM category

UNION ALL

SELECT 'TAG', t.id, t.name
FROM tag t
WHERE EXISTS (
    SELECT 1
    FROM material_tag mt
             JOIN material m ON m.id = mt.material_id
    WHERE mt.tag_id = t.id
      AND m.status = 'PUBLISHED'
);

-- Синхронизация тегов при публикации и снятии материала с публикации.
CREATE OR REPLACE FUNCTION queue_material_tags_catalog_search()
RETURNS TRIGGER
LANGUAGE plpgsql AS '
BEGIN
    IF (OLD.status = ''PUBLISHED'') =
       (NEW.status = ''PUBLISHED'') THEN
        RETURN NULL;
    END IF;

    PERFORM queue_catalog_search(''TAG'', mt.tag_id)
    FROM material_tag mt
    WHERE mt.material_id = NEW.id
    ORDER BY mt.tag_id;

    RETURN NULL;
END;
';

-- Синхронизация при добавлении, удалении или изменении связи с тегом.
CREATE OR REPLACE FUNCTION queue_material_tag_catalog_search()
RETURNS TRIGGER
LANGUAGE plpgsql AS '
BEGIN
    IF TG_OP <> ''INSERT'' THEN
        PERFORM queue_catalog_search(''TAG'', OLD.tag_id);
    END IF;

    IF TG_OP <> ''DELETE'' THEN
        PERFORM queue_catalog_search(''TAG'', NEW.tag_id);
    END IF;

    RETURN NULL;
END;
';

-- Синхронизация при переименовании или удалении самого тега.
CREATE OR REPLACE FUNCTION queue_tag_catalog_search()
RETURNS TRIGGER
LANGUAGE plpgsql AS '
BEGIN
    PERFORM queue_catalog_search(
        ''TAG'',
        CASE WHEN TG_OP = ''DELETE'' THEN OLD.id ELSE NEW.id END
    );

    RETURN NULL;
END;
';

CREATE OR REPLACE TRIGGER catalog_search_material_tags
AFTER UPDATE OF status ON material
    FOR EACH ROW
    EXECUTE FUNCTION queue_material_tags_catalog_search();

CREATE OR REPLACE TRIGGER catalog_search_material_tag
AFTER INSERT OR UPDATE OR DELETE ON material_tag
    FOR EACH ROW
    EXECUTE FUNCTION queue_material_tag_catalog_search();

CREATE OR REPLACE TRIGGER catalog_search_tag
AFTER DELETE OR UPDATE OF name ON tag
FOR EACH ROW
EXECUTE FUNCTION queue_tag_catalog_search();

-- Однократная постановка существующих тегов в очередь индексации.
CREATE TABLE IF NOT EXISTS catalog_search_migration (
                                                        migration_name TEXT PRIMARY KEY,
                                                        applied_at TIMESTAMPTZ NOT NULL DEFAULT now()
    );

WITH first_run AS (
INSERT INTO catalog_search_migration (migration_name)
VALUES ('005-add-tag-search')
ON CONFLICT DO NOTHING
    RETURNING migration_name
    )
INSERT INTO catalog_search_pending (result_type, entity_id)
SELECT result_type, entity_id
FROM catalog_search_document
WHERE result_type = 'TAG'
  AND EXISTS (SELECT 1 FROM first_run)
    ON CONFLICT DO NOTHING;

COMMIT;