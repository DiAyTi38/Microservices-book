package com.pandora.fine.repository;

import com.pandora.fine.entity.Fine;
import com.pandora.fine.enums.FineStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface FineRepository extends JpaRepository<Fine, Long> {

    Optional<Fine> findByLoanId(Long loanId);

    List<Fine> findByPatronIdOrderByCreatedAtDesc(Long patronId);

    List<Fine> findByPatronIdAndStatusOrderByCreatedAtDesc(Long patronId, FineStatus status);

    long countByPatronIdAndStatus(Long patronId, FineStatus status);

    @Query("SELECT COALESCE(SUM(f.amount), 0) FROM Fine f WHERE f.patronId = :patronId AND f.status = :status")
    long sumAmountByPatronIdAndStatus(@Param("patronId") Long patronId, @Param("status") FineStatus status);

    @Query("""
            SELECT f.patronId AS patronId, COALESCE(SUM(f.amount), 0) AS totalAmount
            FROM Fine f
            WHERE f.patronId IN :patronIds AND f.status = :status
            GROUP BY f.patronId
            """)
    List<PatronFineTotalProjection> sumAmountByPatronIdsAndStatus(
            @Param("patronIds") Collection<Long> patronIds,
            @Param("status") FineStatus status);

    @Query("SELECT COALESCE(SUM(f.amount), 0) FROM Fine f WHERE f.status = :status")
    long sumAmountByStatus(@Param("status") FineStatus status);

    long countByStatus(FineStatus status);

    @Query("SELECT COUNT(DISTINCT f.patronId) FROM Fine f WHERE f.status = :status")
    long countDistinctPatronsByStatus(@Param("status") FineStatus status);

    @Query("""
            SELECT f FROM Fine f
            WHERE (:status IS NULL OR f.status = :status)
              AND (:patronId IS NULL OR f.patronId = :patronId)
              AND (:cardNumber IS NULL OR f.cardNumber = :cardNumber)
            """)
    Page<Fine> searchFines(
            @Param("status") FineStatus status,
            @Param("patronId") Long patronId,
            @Param("cardNumber") String cardNumber,
            Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Fine f
            SET f.patronName = :patronName, f.patronEmail = :patronEmail
            WHERE f.patronId = :patronId AND f.status = :status
            """)
    int updatePatronSnapshotByPatronIdAndStatus(
            @Param("patronId") Long patronId,
            @Param("status") FineStatus status,
            @Param("patronName") String patronName,
            @Param("patronEmail") String patronEmail);

    interface PatronFineTotalProjection {
        Long getPatronId();

        Long getTotalAmount();
    }
}
