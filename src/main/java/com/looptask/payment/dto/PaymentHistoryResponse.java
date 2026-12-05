package com.looptask.payment.dto;

import com.looptask.payment.PaymentHistory;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Immutable payment history entry displayed to project participants.
 */
public record PaymentHistoryResponse(
        Long id,
        Long actorUserId,
        String actorName,
        String action,
        BigDecimal amount,
        String referenceNote,
        String note,
        Instant createdAt
) {
    public static PaymentHistoryResponse from(PaymentHistory entry, String actorName) {
        return new PaymentHistoryResponse(
                entry.getId(),
                entry.getActorUserId(),
                actorName,
                entry.getAction(),
                entry.getAmount(),
                entry.getReferenceNote(),
                entry.getNote(),
                entry.getCreatedAt()
        );
    }
}
