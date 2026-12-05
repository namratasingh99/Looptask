package com.looptask.payment.dto;

import com.looptask.payment.MilestoneStatus;
import com.looptask.payment.PaymentMilestone;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Individual milestone state inside a project payment ledger.
 */
public record PaymentMilestoneResponse(
        Long id,
        String title,
        BigDecimal amount,
        MilestoneStatus status,
        boolean payerConfirmed,
        boolean payeeConfirmed,
        String referenceNote,
        Instant updatedAt
) {
    public static PaymentMilestoneResponse from(PaymentMilestone milestone) {
        return new PaymentMilestoneResponse(
                milestone.getId(),
                milestone.getTitle(),
                milestone.getAmount(),
                milestone.getStatus(),
                milestone.isPayerConfirmed(),
                milestone.isPayeeConfirmed(),
                milestone.getReferenceNote(),
                milestone.getUpdatedAt()
        );
    }
}
