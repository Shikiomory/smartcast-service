BEGIN;
SELECT pg_advisory_xact_lock(hashtext('smartcast.schema'));

CREATE TABLE IF NOT EXISTS account_access_revocation (
    keycloak_id TEXT PRIMARY KEY,
    blocked BOOLEAN NOT NULL,
    revoked_through BIGINT NOT NULL
);

COMMIT;
