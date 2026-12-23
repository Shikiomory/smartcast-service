package com.sbertech.app.repository;

import com.sbertech.app.entity.AudioContent;
import com.sbertech.core.dto.AuthorCounts;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MaterialEngagementRepository extends Repository<AudioContent, Long> {
    // Concurrent listeners can share the lock. Unpublishing waits for their transactions.
    @Query(value = "SELECT id FROM material WHERE id = :id AND status = 'PUBLISHED' FOR SHARE",
            nativeQuery = true)
    Optional<Long> lockPublished(long id);

    @Modifying
    @Query(value = """
            INSERT INTO material_view (material_id, playback_id) VALUES (:id, :playbackId)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    void addView(long id, UUID playbackId);

    @Modifying
    @Query(value = """
            INSERT INTO material_like (material_id, user_id) VALUES (:id, :userId)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    void addLike(long id, long userId);

    @Modifying
    @Query(value = """
            DELETE FROM material_like WHERE material_id = :id AND user_id =
                (SELECT id FROM app_user WHERE keycloak_id = :subject)
            """, nativeQuery = true)
    void removeLike(long id, String subject);

    @Query(value = """
            SELECT EXISTS (SELECT 1 FROM material_like l JOIN app_user u ON u.id = l.user_id
                           WHERE l.material_id = :id AND u.keycloak_id = :subject)
            """, nativeQuery = true)
    boolean hasLike(long id, String subject);

    @Query("""
            select m.id, m.title, m.viewCount from AudioContent m
            where m.author.keycloakId = :subject and m.status <> DELETED order by m.id desc
            """)
    List<AuthorCounts.Item> viewsByAuthor(String subject);

    @Query("""
            select m.id, m.title, m.likeCount from AudioContent m
            where m.author.keycloakId = :subject and m.status <> DELETED order by m.id desc
            """)
    List<AuthorCounts.Item> likesByAuthor(String subject);
}
