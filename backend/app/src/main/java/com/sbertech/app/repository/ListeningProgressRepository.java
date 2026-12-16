package com.sbertech.app.repository;

import com.sbertech.app.entity.ContentStatus;
import com.sbertech.app.entity.ListeningProgress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ListeningProgressRepository extends JpaRepository<ListeningProgress, Long> {

    @Query("""
            select progress from ListeningProgress progress
            join fetch progress.material material
            where progress.user.keycloakId = :subject
              and material.status = :status
              and progress.sourceVersion = material.mediaVersion
            order by progress.lastListenedAt desc, progress.id desc
            """)
    List<ListeningProgress> findHistory(@Param("subject") String subject,
                                        @Param("status") ContentStatus status);

    Optional<ListeningProgress> findByUser_KeycloakIdAndMaterial_IdAndSourceVersion(
            String subject, Long materialId, Integer sourceVersion);

    // PostgreSQL atomically inserts or updates one row, even on concurrent requests.
    @Modifying
    @Query(value = """
            INSERT INTO listening_progress (user_id, material_id, source_version, position_ms, last_listened_at)
            VALUES (:userId, :materialId, :sourceVersion, :positionMs, CURRENT_TIMESTAMP)
            ON CONFLICT (user_id, material_id) DO UPDATE
            SET source_version = EXCLUDED.source_version,
                position_ms = EXCLUDED.position_ms,
                last_listened_at = EXCLUDED.last_listened_at
            """, nativeQuery = true)
    void upsert(@Param("userId") Long userId, @Param("materialId") Long materialId,
                @Param("sourceVersion") Integer sourceVersion, @Param("positionMs") long positionMs);
}
