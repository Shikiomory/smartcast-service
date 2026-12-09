package com.sbertech.app.repository;

import com.sbertech.core.dto.ContentStatisticsDto;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ContentStatisticsRepository {
    private static final String TOTALS = """
            SELECT COUNT(*) AS materials_total,
                   COUNT(*) FILTER (WHERE m.status = 'PUBLISHED') AS published_materials,
                   COUNT(*) FILTER (WHERE m.status = 'PENDING_MODERATION') AS pending_materials,
                   COUNT(*) FILTER (WHERE m.status = 'REJECTED') AS rejected_materials,
                   COUNT(*) FILTER (WHERE m.status = 'HIDDEN') AS hidden_materials,
                   COUNT(audio.id) AS audio_files,
                   COUNT(cover.id) AS cover_files,
                   COALESCE(SUM(COALESCE(audio.size_bytes, 0) + COALESCE(cover.size_bytes, 0)), 0) AS uploaded_bytes
            FROM material m
            LEFT JOIN media_asset audio ON audio.id = m.source_audio_id
            LEFT JOIN media_asset cover ON cover.id = m.cover_id
            WHERE m.status <> 'DELETED'
            """;

    private static final RowMapper<ContentStatisticsDto> STATISTICS = (row, index) -> new ContentStatisticsDto(
            row.getLong("materials_total"), row.getLong("published_materials"), row.getLong("pending_materials"),
            row.getLong("rejected_materials"), row.getLong("hidden_materials"), row.getLong("audio_files"),
            row.getLong("cover_files"), row.getLong("uploaded_bytes"));

    private final JdbcTemplate jdbc;

    public ContentStatisticsDto getTotals() {
        return jdbc.queryForObject(TOTALS, STATISTICS);
    }

    public ContentStatisticsDto getTotalsForUser(String keycloakId) {
        return jdbc.queryForObject(TOTALS + """
                AND m.author_id = (SELECT id FROM app_user WHERE keycloak_id = ?)
                """, STATISTICS, keycloakId);
    }
}
