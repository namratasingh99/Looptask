package com.looptask.application;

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
 * Freelance proposal submitted by a college-verified student for an OPEN marketplace task.
 */
@Entity
@Table(name = "applications")
public class Application {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_id", nullable = false)
    private Long taskId;

    @Column(name = "applicant_user_id", nullable = false)
    private Long applicantUserId;

    @Column(name = "proposed_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal proposedAmount;

    @Column(name = "estimated_days")
    private Integer estimatedDays;

    @Column(name = "cover_letter", nullable = false, columnDefinition = "TEXT")
    private String coverLetter;

    @Column(name = "portfolio_note", length = 500)
    private String portfolioNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ApplicationStatus status = ApplicationStatus.PENDING;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Application() {
    }

    public Application(
            Long taskId,
            Long applicantUserId,
            BigDecimal proposedAmount,
            Integer estimatedDays,
            String coverLetter,
            String portfolioNote
    ) {
        this.taskId = taskId;
        this.applicantUserId = applicantUserId;
        this.proposedAmount = proposedAmount;
        this.estimatedDays = estimatedDays;
        this.coverLetter = coverLetter;
        this.portfolioNote = portfolioNote;
        this.status = ApplicationStatus.PENDING;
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

    public Long getTaskId() {
        return taskId;
    }

    public Long getApplicantUserId() {
        return applicantUserId;
    }

    public BigDecimal getProposedAmount() {
        return proposedAmount;
    }

    public Integer getEstimatedDays() {
        return estimatedDays;
    }

    public String getCoverLetter() {
        return coverLetter;
    }

    public String getPortfolioNote() {
        return portfolioNote;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public String getDecisionNote() {
        return decisionNote;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void resubmit(BigDecimal proposedAmount, Integer estimatedDays, String coverLetter, String portfolioNote) {
        if (this.status != ApplicationStatus.WITHDRAWN) {
            throw new BusinessException("You have already applied to this task.", HttpStatus.CONFLICT);
        }
        this.proposedAmount = proposedAmount;
        this.estimatedDays = estimatedDays;
        this.coverLetter = coverLetter;
        this.portfolioNote = portfolioNote;
        this.status = ApplicationStatus.PENDING;
        this.decisionNote = null;
        this.decidedAt = null;
    }

    public void accept(String decisionNote, Instant now) {
        if (this.status != ApplicationStatus.PENDING) {
            throw new BusinessException("Only PENDING applications can be accepted.", HttpStatus.CONFLICT);
        }
        this.status = ApplicationStatus.ACCEPTED;
        this.decisionNote = decisionNote;
        this.decidedAt = now;
    }

    public void reject(String decisionNote, Instant now) {
        if (this.status != ApplicationStatus.PENDING) {
            throw new BusinessException("Only PENDING applications can be rejected.", HttpStatus.CONFLICT);
        }
        this.status = ApplicationStatus.REJECTED;
        this.decisionNote = decisionNote;
        this.decidedAt = now;
    }

    public void withdraw(Instant now) {
        if (this.status != ApplicationStatus.PENDING) {
            throw new BusinessException("Only PENDING applications can be withdrawn.", HttpStatus.CONFLICT);
        }
        this.status = ApplicationStatus.WITHDRAWN;
        this.decidedAt = now;
    }
}
