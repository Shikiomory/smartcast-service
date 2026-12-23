--liquibase formatted sql

--changeset smartcast:006-create-material-engagement splitStatements:true
BEGIN;

SELECT pg_advisory_xact_lock(hashtext('smartcast.schema'));

-- The player reuses the same UUID when retrying a playback event.
CREATE TABLE IF NOT EXISTS material_view (
    material_id BIGINT NOT NULL REFERENCES material (id) ON DELETE CASCADE,
    playback_id UUID NOT NULL,
    PRIMARY KEY (material_id, playback_id)
);

CREATE TABLE IF NOT EXISTS material_like (
    material_id BIGINT NOT NULL REFERENCES material (id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    PRIMARY KEY (material_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_material_like_user ON material_like (user_id);

COMMIT;

--rollback DROP TABLE material_like;
--rollback DROP TABLE material_view;
