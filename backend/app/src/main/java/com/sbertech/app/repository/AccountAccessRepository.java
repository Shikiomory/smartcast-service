package com.sbertech.app.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;

@Repository
@RequiredArgsConstructor
public class AccountAccessRepository {
    private final JdbcTemplate jdbc;

    public void lock(String subject) {
        jdbc.queryForList("SELECT pg_advisory_xact_lock(hashtext('smartcast.account-access'), hashtext(?))", subject);
    }

    public void block(String subject) {
        revoke(subject, true);
    }

    public void revokeSessions(String subject) {
        revoke(subject, false);
    }

    private void revoke(String subject, boolean blocked) {
        jdbc.update("""
                INSERT INTO account_access_revocation (keycloak_id, blocked, revoked_through)
                VALUES (?, ?, ?)
                ON CONFLICT (keycloak_id) DO UPDATE SET
                    blocked = account_access_revocation.blocked OR EXCLUDED.blocked,
                    revoked_through = GREATEST(account_access_revocation.revoked_through, EXCLUDED.revoked_through)
                """, subject, blocked, Instant.now().getEpochSecond());
    }

    public void unblock(String subject) {
        jdbc.update("UPDATE account_access_revocation SET blocked = false WHERE keycloak_id = ?", subject);
    }

    public boolean isRevoked(String subject, Instant issuedAt) {
        long issuedSecond = issuedAt == null ? Long.MIN_VALUE : issuedAt.getEpochSecond();
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM account_access_revocation
                    WHERE keycloak_id = ? AND (blocked OR revoked_through >= ?)
                )
                """, Boolean.class, subject, issuedSecond));
    }
}
