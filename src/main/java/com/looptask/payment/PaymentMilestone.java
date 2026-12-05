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
 * Optional payment milestone broken down under a project's payment record.
 */
@Entity
@Table(name = "payment_milestones")
public class PaymentMilestone {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "payment_record_id", nullable = false)
    private Long paymentRecordId;

    @Column(name = "title", nullable = false, length = 140)
    private String title;

    @Column(name = "amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private MilestoneStatus status = MilestoneStatus.PENDING;

    @Column(name = "payer_confirmed", nullable = false)
    private boolean payerConfirmed = false;

    @Column(name = "payee_confirmed", nullable = false)
    private boolean payeeConfirmed = false;

    @Column(name = "reference_note", length = 120)
    private String referenceNote;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PaymentMilestone() {
    }

    public PaymentMilestone(Long paymentRecordId, String title, BigDecimal amount) {
        this.paymentRecordId = paymentRecordId;
        this.title = title;
        this.amount = amount;
        this.status = MilestoneStatus.PENDING;
    }

    @PrePersist
    @PreUpdate
    void touch() {
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getPaymentRecordId() {
        return paymentRecordId;
    }

    public String getTitle() {
        return title;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public MilestoneStatus getStatus() {
        return status;
    }

    public boolean isPayerConfirmed() {
        return payerConfirmed;
    }

    public boolean isPayeeConfirmed() {
        return payeeConfirmed;
    }

    public String getReferenceNote() {
        return referenceNote;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void markPaidByPayer(String referenceNote) {
        if (this.status == MilestoneStatus.CONFIRMED || this.payerConfirmed) {
            throw new BusinessException("Milestone payment has already been confirmed by the creator.",
                    HttpStatus.CONFLICT);
        }
        this.payerConfirmed = true;
        this.referenceNote = referenceNote;
        this.status = MilestoneStatus.MARKED_PAID;
    }

    public void confirmByPayee() {
        if (!this.payerConfirmed) {
            throw new BusinessException("Payer must mark this milestone paid before freelancer can confirm receipt.",
                    HttpStatus.CONFLICT);
        }
        if (this.status == MilestoneStatus.CONFIRMED || this.payeeConfirmed) {
            throw new BusinessException("Milestone receipt has already been confirmed by the freelancer.",
                    HttpStatus.CONFLICT);
        }
        this.payeeConfirmed = true;
        this.status = MilestoneStatus.CONFIRMED;
    }
}
