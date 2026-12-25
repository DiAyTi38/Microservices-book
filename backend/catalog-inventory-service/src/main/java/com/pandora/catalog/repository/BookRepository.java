package com.pandora.catalog.repository;

import com.pandora.catalog.domain.entity.Book;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface BookRepository extends JpaRepository<Book, Long> {

    boolean existsByIsbnAndDeletedAtIsNull(String isbn);

    boolean existsByIsbnAndIdNotAndDeletedAtIsNull(String isbn, Long id);

    boolean existsByIdAndDeletedAtIsNull(Long id);

    Optional<Book> findByIdAndDeletedAtIsNull(Long id);

    long countByDeletedAtIsNull();

    @EntityGraph(attributePaths = {"author", "category"})
    @Query("SELECT b FROM Book b WHERE b.id = :id AND b.deletedAt IS NULL")
    Optional<Book> findDetailById(@Param("id") Long id);

    @Query(
            value = """
                    SELECT b FROM Book b
                    JOIN FETCH b.author a
                    JOIN FETCH b.category c
                    WHERE b.deletedAt IS NULL
                      AND (:hasKeyword = false
                           OR LOWER(b.title) LIKE :keywordPattern
                           OR LOWER(b.isbn) LIKE :keywordPattern
                           OR LOWER(a.name) LIKE :keywordPattern
                           OR LOWER(b.ddcCode) LIKE :keywordPattern
                           OR LOWER(b.shelfLocation) LIKE :keywordPattern)
                      AND (:hasCategory = false OR c.id = :categoryId)
                      AND (:hasFeatured = false OR b.featured = :featured)
                      AND (:availableOnly = false OR EXISTS (
                           SELECT 1 FROM BookCopy bc
                           WHERE bc.book.id = b.id
                             AND bc.deletedAt IS NULL
                             AND bc.status = com.pandora.catalog.domain.enums.CopyStatus.AVAILABLE
                      ))
                    """,
            countQuery = """
                    SELECT COUNT(b) FROM Book b
                    JOIN b.author a
                    JOIN b.category c
                    WHERE b.deletedAt IS NULL
                      AND (:hasKeyword = false
                           OR LOWER(b.title) LIKE :keywordPattern
                           OR LOWER(b.isbn) LIKE :keywordPattern
                           OR LOWER(a.name) LIKE :keywordPattern
                           OR LOWER(b.ddcCode) LIKE :keywordPattern
                           OR LOWER(b.shelfLocation) LIKE :keywordPattern)
                      AND (:hasCategory = false OR c.id = :categoryId)
                      AND (:hasFeatured = false OR b.featured = :featured)
                      AND (:availableOnly = false OR EXISTS (
                           SELECT 1 FROM BookCopy bc
                           WHERE bc.book.id = b.id
                             AND bc.deletedAt IS NULL
                             AND bc.status = com.pandora.catalog.domain.enums.CopyStatus.AVAILABLE
                      ))
                    """
    )
    Page<Book> searchBooks(
            @Param("hasKeyword") boolean hasKeyword,
            @Param("keywordPattern") String keywordPattern,
            @Param("hasCategory") boolean hasCategory,
            @Param("categoryId") Long categoryId,
            @Param("hasFeatured") boolean hasFeatured,
            @Param("featured") boolean featured,
            @Param("availableOnly") boolean availableOnly,
            Pageable pageable
    );
}
