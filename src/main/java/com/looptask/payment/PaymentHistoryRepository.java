package com.looptask.payment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentHistoryRepository extends JpaRepository<PaymentHistory, Long> {

    List<PaymentHistory> findByPaymentRecordIdOrderByCreatedAtDesc(Long paymentRecordId);
}
