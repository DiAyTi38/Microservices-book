package com.pandora.catalog.repository;

import com.pandora.catalog.domain.entity.Author;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuthorRepository extends JpaRepository<Author, Long> {

    boolean existsByNameIgnoreCase(String name);

    @Query("""
            SELECT a FROM Author a
            WHERE (:hasKeyword = false OR LOWER(a.name) LIKE :keywordPattern)
            ORDER BY a.name ASC
            """)
    Page<Author> search(
            @Param("hasKeyword") boolean hasKeyword,
            @Param("keywordPattern") String keywordPattern,
            Pageable pageable
    );
}
