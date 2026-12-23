package com.sbertech.app.repository;

import com.sbertech.app.entity.Tag;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface TagRepository extends JpaRepository<Tag, Long> {

    List<Tag> findAllByNameIn(Collection<String> names);

    @Modifying
    @Query(value = """
            INSERT INTO tag (name)
            VALUES (:name)
            ON CONFLICT (name) DO NOTHING
            """, nativeQuery = true)
    void insertIfAbsent(@Param("name") String name);
}