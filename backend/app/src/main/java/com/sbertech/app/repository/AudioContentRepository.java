package com.sbertech.app.repository;

import com.sbertech.app.entity.AudioContent;
import com.sbertech.app.entity.ContentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.sbertech.app.entity.ContentType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface AudioContentRepository extends JpaRepository<AudioContent, Long> {

    List<AudioContent> findAllByAuthor_Id(Long authorId);

    List<AudioContent> findAllByStatus(ContentStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select material from AudioContent material where material.id = :id")
    Optional<AudioContent> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"author", "category", "cover"})
    @Query("""
        SELECT m FROM AudioContent m
        WHERE m.status = :status
          AND (:categoryId IS NULL OR m.category.id = :categoryId)
          AND (:type IS NULL OR m.type = :type)
          AND (:tag IS NULL OR EXISTS (
              SELECT t.id FROM m.tags t WHERE t.name = :tag
          ))
        ORDER BY m.id DESC
        """)
    Page<AudioContent> findFiltered(
            @Param("status") ContentStatus status,
            @Param("categoryId") Long categoryId,
            @Param("type") ContentType type,
            @Param("tag") String tag,
            Pageable pageable);

    long countByStatusAndType(ContentStatus status, ContentType type);

    interface CategoryCount {
        Long getId();
        String getName();
        Long getCount();
    }

    @Query("""
        SELECT m.category.id AS id,
               m.category.name AS name,
               COUNT(m) AS count
        FROM AudioContent m
        WHERE m.status = :status
          AND (:type IS NULL OR m.type = :type)
        GROUP BY m.category.id, m.category.name
        ORDER BY COUNT(m) DESC, m.category.name ASC
        """)
    List<CategoryCount> countByCategory(
            @Param("status") ContentStatus status,
            @Param("type") ContentType type);


    @EntityGraph(attributePaths = {
            "author", "category", "cover", "sourceAudio", "streamAudio"
    })
    Page<AudioContent> findAllByAuthor_IdAndStatusNot(
            Long authorId,
            ContentStatus status,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"author", "category", "cover"})
    Page<AudioContent> findAllByStatus(
            ContentStatus status,
            Pageable pageable
    );
}
