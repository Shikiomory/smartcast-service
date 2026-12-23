package com.sbertech.app.repository;

import com.sbertech.app.entity.AudioContent;
import com.sbertech.app.entity.ContentStatus;
import com.sbertech.core.dto.AuthorDto;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AudioContentRepository extends JpaRepository<AudioContent, Long> {

    List<AudioContent> findAllByAuthor_Id(Long authorId);

    List<AudioContent> findAllByStatus(ContentStatus status);

    @Query("""
            select distinct a.id, a.displayName from AudioContent m join m.author a
            where m.status = PUBLISHED order by a.displayName, a.id
            """)
    List<AuthorDto> findPublishedAuthors();

    // Keep the header independent of the current search term and page.
    @EntityGraph(attributePaths = {"author.avatar", "cover"})
    @Query("""
            select m from AudioContent m where m.author.id = :authorId and m.status = PUBLISHED
            order by case when m.cover is null then 1 else 0 end, m.id desc limit 1
            """)
    Optional<AudioContent> findAuthorHeader(long authorId);

    @EntityGraph(attributePaths = {"author", "cover", "category"})
    Page<AudioContent> findByAuthor_IdAndStatusAndTitleContainingIgnoreCase(
            long authorId, ContentStatus status, String title, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select material from AudioContent material where material.id = :id")
    Optional<AudioContent> findByIdForUpdate(@Param("id") Long id);
}
