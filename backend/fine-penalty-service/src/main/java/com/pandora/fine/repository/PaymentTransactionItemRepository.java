package com.pandora.fine.repository;

import com.pandora.fine.entity.PaymentTransactionItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentTransactionItemRepository extends JpaRepository<PaymentTransactionItem, Long> {

    List<PaymentTransactionItem> findByTransactionId(Long transactionId);
}
