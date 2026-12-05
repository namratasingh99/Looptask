package com.looptask.payment;

import com.looptask.common.exception.BusinessException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Auditable offline/UPI payment tracking ledger tied to a single freelance project.
 */
@Entity
@Table(name = "payment_records")
public class PaymentRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false, unique = true)
    private Long projectId;

    @Column(name = "payer_user_id", nullable = false)
    private Long payerUserId;

    @Column(name = "payee_user_id", nullable = false)
    private Long payeeUserId;

    @Column(name = "agreed_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal agreedAmount;

    @Column(name = "paid_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal paidAmount = BigDecimal.ZERO;

    @Column(name = "currency", nullable = false, length = 10)
    private String currency = "INR";

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 30)
    private PaymentMethod paymentMethod;

    @Column(name = "reference_note", length = 120)
    private String referenceNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PaymentStatus status = PaymentStatus.UNPAID;

    @Column(name = "payer_confirmed", nullable = false)
    private boolean payerConfirmed = false;

    @Column(name = "payer_confirmed_at")
    private Instant payerConfirmedAt;

    @Column(name = "payee_confirmed", nullable = false)
    private boolean payeeConfirmed = false;

    @Column(name = "payee_confirmed_at")
    private Instant payeeConfirmedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PaymentRecord() {
    }

    public PaymentRecord(Long projectId, Long payerUserId, Long payeeUserId, BigDecimal agreedAmount) {
        this.projectId = projectId;
        this.payerUserId = payerUserId;
        this.payeeUserId = payeeUserId;
        this.agreedAmount = agreedAmount;
        this.paidAmount = BigDecimal.ZERO;
        this.currency = "INR";
        this.status = PaymentStatus.UNPAID;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getProjectId() {
        return projectId;
    }

    public Long getPayerUserId() {
        return payerUserId;
    }

    public Long getPayeeUserId() {
        return payeeUserId;
    }

    public BigDecimal getAgreedAmount() {
        return agreedAmount;
    }

    public BigDecimal getPaidAmount() {
        return paidAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public String getReferenceNote() {
        return referenceNote;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public boolean isPayerConfirmed() {
        return payerConfirmed;
    }

    public Instant getPayerConfirmedAt() {
        return payerConfirmedAt;
    }

    public boolean isPayeeConfirmed() {
        return payeeConfirmed;
    }

    public Instant getPayeeConfirmedAt() {
        return payeeConfirmedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public boolean isParticipant(Long userId) {
        return payerUserId.equals(userId) || payeeUserId.equals(userId);
    }

    public void markPaidByPayer(
            BigDecimal paidAmount,
            PaymentMethod method,
            String referenceNote,
            Instant now
    ) {
        if (paidAmount == null || paidAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("Paid amount must be greater than zero.", HttpStatus.BAD_REQUEST);
        }
        if (this.agreedAmount != null && paidAmount.compareTo(this.agreedAmount) > 0) {
            throw new BusinessException("Paid amount cannot exceed the agreed project budget.", HttpStatus.BAD_REQUEST);
        }
        if (this.status == PaymentStatus.CONFIRMED_BY_BOTH) {
            throw new BusinessException("Payment is already confirmed by both parties.", HttpStatus.CONFLICT);
        }
        if (this.payerConfirmed && this.status == PaymentStatus.MARKED_PAID_BY_CREATOR) {
            throw new BusinessException(
                    "Creator has already confirmed payment. Awaiting freelancer receipt confirmation.",
                    HttpStatus.CONFLICT
            );
        }
        this.paidAmount = paidAmount;
        this.paymentMethod = method;
        this.referenceNote = referenceNote;
        this.payerConfirmed = true;
        this.payerConfirmedAt = now;
        this.payeeConfirmed = false;
        this.payeeConfirmedAt = null;
        this.status = paidAmount.compareTo(this.agreedAmount) < 0
                ? PaymentStatus.PARTIALLY_PAID
                : PaymentStatus.MARKED_PAID_BY_CREATOR;
    }

    public void confirmReceiptByPayee(Instant now) {
        if (this.status == PaymentStatus.DISPUTED) {
            throw new BusinessException(
                    "Cannot confirm receipt while payment is flagged as disputed. Record an updated payment first.",
                    HttpStatus.CONFLICT
            );
        }
        if (!this.payerConfirmed || this.paidAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(
                    "The task creator must record a payment before the freelancer can confirm receipt.",
                    HttpStatus.CONFLICT
            );
        }
        if (this.status == PaymentStatus.CONFIRMED_BY_BOTH || this.payeeConfirmed) {
            throw new BusinessException("Payment receipt has already been confirmed by the freelancer.",
                    HttpStatus.CONFLICT);
        }
        this.payeeConfirmed = true;
        this.payeeConfirmedAt = now;
        this.status = this.paidAmount.compareTo(this.agreedAmount) >= 0
                ? PaymentStatus.CONFIRMED_BY_BOTH
                : PaymentStatus.PARTIALLY_PAID;
    }

    public void markDisputed() {
        if (this.status == PaymentStatus.CONFIRMED_BY_BOTH) {
            throw new BusinessException("A mutually confirmed payment cannot be marked disputed.",
                    HttpStatus.CONFLICT);
        }
        if (this.status == PaymentStatus.DISPUTED) {
            throw new BusinessException("This payment is already flagged as disputed.", HttpStatus.CONFLICT);
        }
        this.status = PaymentStatus.DISPUTED;
    }
}
