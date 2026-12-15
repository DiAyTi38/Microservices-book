package com.pandora.fine.repository;

import com.pandora.fine.entity.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {

    Optional<PaymentTransaction> findByReferenceCode(String referenceCode);

    List<PaymentTransaction> findByFineIdOrderByPaidAtDesc(Long fineId);

    List<PaymentTransaction> findByPatronIdOrderByPaidAtDesc(Long patronId);

    @Query("SELECT COALESCE(SUM(p.amountPaid), 0) FROM PaymentTransaction p")
    long sumTotalCollected();

    @Query("SELECT COALESCE(SUM(p.amountPaid), 0) FROM PaymentTransaction p WHERE p.paidAt >= :startOfDay AND p.paidAt < :endOfDay")
    long sumCollectedBetween(@Param("startOfDay") OffsetDateTime startOfDay, @Param("endOfDay") OffsetDateTime endOfDay);

    long countByPaidAtGreaterThanEqualAndPaidAtLessThan(OffsetDateTime startOfDay, OffsetDateTime endOfDay);
}
