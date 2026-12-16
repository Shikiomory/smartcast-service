package com.sbertech.app.search;

import com.sbertech.core.dto.CatalogSearchPage.Item;
import com.sbertech.core.dto.CatalogSearchPage.Type;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
class CatalogSearchRepository {
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate namedJdbc;

    void seedCatalog(String indexUuid) {
        int inserted = jdbc.update("""
                INSERT INTO catalog_search_seed (index_uuid) VALUES (?)
                ON CONFLICT DO NOTHING
                """, indexUuid);
        if (inserted == 0) {
            return;
        }
        jdbc.update("""
                INSERT INTO catalog_search_pending (result_type, entity_id)
                SELECT result_type, entity_id FROM catalog_search_document
                ON CONFLICT DO NOTHING
                """);
    }

    boolean tryLockIndexer() {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT pg_try_advisory_xact_lock(hashtext('smartcast.catalog-search'))", Boolean.class));
    }

    List<DocumentKey> lockBatch() {
        return jdbc.query("""
                SELECT result_type, entity_id
                FROM catalog_search_pending
                ORDER BY queued_at, result_type, entity_id
                LIMIT 250
                FOR UPDATE SKIP LOCKED
                """, (row, number) -> new DocumentKey(Type.valueOf(row.getString("result_type")),
                row.getLong("entity_id")));
    }

    List<IndexChange> readChanges(List<DocumentKey> keys) {
        // READ COMMITTED takes a fresh snapshot after the queue locks were acquired.
        var names = currentItems(keys.stream().map(DocumentKey::id).distinct().toList()).stream()
                .collect(Collectors.toMap(item -> new DocumentKey(item.type(), item.id()), Item::name));
        return keys.stream().map(key -> new IndexChange(key.type(), key.id(), names.get(key))).toList();
    }

    boolean hasPendingChanges() {
        // A locked row can be skipped by lockBatch(), but still counts as pending.
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM catalog_search_pending)", Boolean.class));
    }

    void acknowledge(List<IndexChange> changes) {
        jdbc.batchUpdate("DELETE FROM catalog_search_pending WHERE result_type = ? AND entity_id = ?",
                changes, changes.size(), (statement, change) -> {
                    statement.setString(1, change.type().name());
                    statement.setLong(2, change.id());
                });
    }

    Set<Item> currentItems(List<Long> ids) {
        if (ids.isEmpty()) {
            return Set.of();
        }
        RowMapper<Item> mapper = (row, number) -> new Item(Type.valueOf(row.getString("result_type")),
                row.getLong("entity_id"), row.getString("name"));
        return new HashSet<>(namedJdbc.query("""
                SELECT result_type, entity_id, name FROM catalog_search_document WHERE entity_id IN (:ids)
                """, Map.of("ids", ids), mapper));
    }

    record DocumentKey(Type type, long id) {}

    record IndexChange(Type type, long id, String name) {}
}
