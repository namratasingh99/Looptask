package com.looptask.payment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentMilestoneRepository extends JpaRepository<PaymentMilestone, Long> {

    List<PaymentMilestone> findByPaymentRecordIdOrderByIdAsc(Long paymentRecordId);
}
