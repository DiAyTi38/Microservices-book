package com.pandora.borrowing.repository;

import com.pandora.borrowing.domain.entity.Loan;
import com.pandora.borrowing.domain.enums.LoanStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface LoanRepository extends JpaRepository<Loan, Long> {

    long countByPatronIdAndStatus(Long patronId, LoanStatus status);

    /**
     * Transaction-scoped PostgreSQL advisory lock per patronId to serialize concurrent checkouts
     * and enforce the 5-book active loan quota without holding locks across remote HTTP calls (M3).
     */
    @Query(value = "SELECT 1 FROM pg_advisory_xact_lock(CAST(:patronId AS BIGINT))", nativeQuery = true)
    Integer acquirePatronCheckoutLock(@Param("patronId") Long patronId);

    boolean existsByPatronIdAndBookIdAndStatus(Long patronId, Long bookId, LoanStatus status);

    boolean existsByCopyBarcodeAndStatus(String copyBarcode, LoanStatus status);

    boolean existsByPatronIdAndStatusAndDueDateLessThanEqual(
            Long patronId,
            LoanStatus status,
            LocalDate cutoffDate
    );

    Optional<Loan> findByCopyBarcodeAndStatus(String copyBarcode, LoanStatus status);

    Page<Loan> findByPatronId(Long patronId, Pageable pageable);

    Page<Loan> findByPatronIdAndStatus(Long patronId, LoanStatus status, Pageable pageable);

    List<Loan> findByPatronIdAndStatusOrderByDueDateAsc(Long patronId, LoanStatus status);

    Page<Loan> findByCardNumber(String cardNumber, Pageable pageable);

    Page<Loan> findByStatus(LoanStatus status, Pageable pageable);

    Page<Loan> findByCardNumberAndStatus(String cardNumber, LoanStatus status, Pageable pageable);

    /**
     * Loans with status ACTIVE whose dueDate <= cutoffDate (e.g. today - minDaysLate).
     */
    List<Loan> findByStatusAndDueDateLessThanEqualOrderByDueDateAsc(LoanStatus status, LocalDate cutoffDate);

    /**
     * Loans with status ACTIVE whose dueDate == targetDueDate (e.g. today + 2 days).
     */
    List<Loan> findByStatusAndDueDateOrderByIdAsc(LoanStatus status, LocalDate targetDueDate);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Loan l
            SET l.patronName = :patronName, l.patronEmail = :patronEmail
            WHERE l.patronId = :patronId AND l.status = :status
            """)
    int updatePatronSnapshotByPatronIdAndStatus(
            @Param("patronId") Long patronId,
            @Param("status") LoanStatus status,
            @Param("patronName") String patronName,
            @Param("patronEmail") String patronEmail
    );
}
