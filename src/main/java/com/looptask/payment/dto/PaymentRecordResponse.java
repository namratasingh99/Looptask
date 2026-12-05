package com.looptask.payment.dto;

import com.looptask.payment.PaymentMethod;
import com.looptask.payment.PaymentRecord;
import com.looptask.payment.PaymentStatus;
import com.looptask.project.ProjectStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Complete project payment tracking summary including dual-confirmation flags, milestones, and history.
 */
public record PaymentRecordResponse(
        Long id,
        Long projectId,
        Long taskId,
        String projectTitle,
        ProjectStatus projectStatus,
        Long payerUserId,
        String payerName,
        Long payeeUserId,
        String payeeName,
        BigDecimal agreedAmount,
        BigDecimal paidAmount,
        String currency,
        PaymentMethod paymentMethod,
        String referenceNote,
        PaymentStatus status,
        boolean payerConfirmed,
        Instant payerConfirmedAt,
        boolean payeeConfirmed,
        Instant payeeConfirmedAt,
        List<PaymentMilestoneResponse> milestones,
        List<PaymentHistoryResponse> history,
        Instant updatedAt
) {
    public PaymentRecordResponse(
            Long id,
            Long projectId,
            Long payerUserId,
            String payerName,
            Long payeeUserId,
            String payeeName,
            BigDecimal agreedAmount,
            BigDecimal paidAmount,
            String currency,
            PaymentMethod paymentMethod,
            String referenceNote,
            PaymentStatus status,
            boolean payerConfirmed,
            Instant payerConfirmedAt,
            boolean payeeConfirmed,
            Instant payeeConfirmedAt,
            List<PaymentMilestoneResponse> milestones,
            List<PaymentHistoryResponse> history,
            Instant updatedAt
    ) {
        this(
                id, projectId, null, null, null,
                payerUserId, payerName, payeeUserId, payeeName,
                agreedAmount, paidAmount, currency, paymentMethod, referenceNote,
                status, payerConfirmed, payerConfirmedAt, payeeConfirmed, payeeConfirmedAt,
                milestones, history, updatedAt
        );
    }

    public static PaymentRecordResponse from(
            PaymentRecord record,
            Long taskId,
            String projectTitle,
            ProjectStatus projectStatus,
            String payerName,
            String payeeName,
            List<PaymentMilestoneResponse> milestones,
            List<PaymentHistoryResponse> history
    ) {
        return new PaymentRecordResponse(
                record.getId(),
                record.getProjectId(),
                taskId,
                projectTitle,
                projectStatus,
                record.getPayerUserId(),
                payerName,
                record.getPayeeUserId(),
                payeeName,
                record.getAgreedAmount(),
                record.getPaidAmount(),
                record.getCurrency(),
                record.getPaymentMethod(),
                record.getReferenceNote(),
                record.getStatus(),
                record.isPayerConfirmed(),
                record.getPayerConfirmedAt(),
                record.isPayeeConfirmed(),
                record.getPayeeConfirmedAt(),
                milestones,
                history,
                record.getUpdatedAt()
        );
    }
}
