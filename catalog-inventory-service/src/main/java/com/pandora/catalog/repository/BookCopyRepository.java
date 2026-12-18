package com.pandora.catalog.repository;

import com.pandora.catalog.domain.entity.BookCopy;
import com.pandora.catalog.domain.enums.CopyStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BookCopyRepository extends JpaRepository<BookCopy, Long> {

    boolean existsByBarcode(String barcode);

    @Query(value = "SELECT nextval('book_copy_barcode_seq')", nativeQuery = true)
    Long nextBarcodeSequenceValue();

    boolean existsByBookIdAndStatusIn(Long bookId, Collection<CopyStatus> statuses);

    @Query("""
            SELECT bc FROM BookCopy bc
            JOIN FETCH bc.book b
            WHERE bc.barcode = :barcode
            """)
    Optional<BookCopy> findByBarcodeWithBook(@Param("barcode") String barcode);

    @Query("""
            SELECT bc FROM BookCopy bc
            JOIN FETCH bc.book b
            WHERE b.id = :bookId
            ORDER BY bc.barcode ASC
            """)
    List<BookCopy> findAllByBookIdOrderByBarcodeAsc(@Param("bookId") Long bookId);

    @Query(
            value = """
                    SELECT bc FROM BookCopy bc
                    JOIN FETCH bc.book b
                    WHERE (:hasBookId = false OR b.id = :bookId)
                      AND (:hasStatus = false OR bc.status = :status)
                      AND (:hasKeyword = false
                           OR LOWER(bc.barcode) LIKE :keywordPattern
                           OR LOWER(b.title) LIKE :keywordPattern
                           OR LOWER(b.isbn) LIKE :keywordPattern)
                    """,
            countQuery = """
                    SELECT COUNT(bc) FROM BookCopy bc
                    JOIN bc.book b
                    WHERE (:hasBookId = false OR b.id = :bookId)
                      AND (:hasStatus = false OR bc.status = :status)
                      AND (:hasKeyword = false
                           OR LOWER(bc.barcode) LIKE :keywordPattern
                           OR LOWER(b.title) LIKE :keywordPattern
                           OR LOWER(b.isbn) LIKE :keywordPattern)
                    """
    )
    Page<BookCopy> searchCopies(
            @Param("hasBookId") boolean hasBookId,
            @Param("bookId") Long bookId,
            @Param("hasStatus") boolean hasStatus,
            @Param("status") CopyStatus status,
            @Param("hasKeyword") boolean hasKeyword,
            @Param("keywordPattern") String keywordPattern,
            Pageable pageable
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE BookCopy bc
            SET bc.status = :newStatus, bc.updatedAt = :now
            WHERE bc.barcode = :barcode AND bc.status = :expectedStatus
            """)
    int updateStatusAtomically(
            @Param("barcode") String barcode,
            @Param("expectedStatus") CopyStatus expectedStatus,
            @Param("newStatus") CopyStatus newStatus,
            @Param("now") OffsetDateTime now
    );

    @Query("""
            SELECT bc.book.id AS bookId,
                   COUNT(bc) AS totalCopies,
                   COALESCE(SUM(CASE WHEN bc.status = com.pandora.catalog.domain.enums.CopyStatus.AVAILABLE THEN 1 ELSE 0 END), 0) AS availableCopies,
                   COALESCE(SUM(CASE WHEN bc.status = com.pandora.catalog.domain.enums.CopyStatus.BORROWED THEN 1 ELSE 0 END), 0) AS borrowedCopies,
                   COALESCE(SUM(CASE WHEN bc.status = com.pandora.catalog.domain.enums.CopyStatus.HELD THEN 1 ELSE 0 END), 0) AS heldCopies
            FROM BookCopy bc
            WHERE bc.book.id IN :bookIds
            GROUP BY bc.book.id
            """)
    List<BookCopyCountProjection> countCopiesByBookIds(@Param("bookIds") Collection<Long> bookIds);

    long countByStatus(CopyStatus status);

    @Query("""
            SELECT COUNT(b) FROM Book b
            WHERE NOT EXISTS (
                SELECT 1 FROM BookCopy bc
                WHERE bc.book.id = b.id AND bc.status = com.pandora.catalog.domain.enums.CopyStatus.AVAILABLE
            )
            """)
    long countBooksWithNoAvailableCopies();

    void deleteAllByBookId(Long bookId);
}
