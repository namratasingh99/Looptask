package com.looptask.account;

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

import java.time.Instant;

/**
 * Tracks Super-Admin-approved deletion requests submitted by College Administrators.
 */
@Entity
@Table(name = "admin_deletion_requests")
public class AdminDeletionRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "requester_user_id", nullable = false)
    private Long requesterUserId;

    @Column(name = "college_id", nullable = false)
    private Long collegeId;

    @Column(name = "requester_name", nullable = false, length = 120)
    private String requesterName;

    @Column(name = "requester_email", nullable = false, length = 255)
    private String requesterEmail;

    @Column(name = "reason", length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AdminDeletionStatus status = AdminDeletionStatus.PENDING;

    @Column(name = "reviewed_by_user_id")
    private Long reviewedByUserId;

    @Column(name = "review_note", length = 500)
    private String reviewNote;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AdminDeletionRequest() {
    }

    public AdminDeletionRequest(
            Long requesterUserId,
            Long collegeId,
            String requesterName,
            String requesterEmail,
            String reason,
            Instant now
    ) {
        this.requesterUserId = requesterUserId;
        this.collegeId = collegeId;
        this.requesterName = requesterName;
        this.requesterEmail = requesterEmail;
        this.reason = reason;
        this.status = AdminDeletionStatus.PENDING;
        this.requestedAt = now;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.requestedAt == null) {
            this.requestedAt = now;
        }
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

    public Long getRequesterUserId() {
        return requesterUserId;
    }

    public Long getCollegeId() {
        return collegeId;
    }

    public String getRequesterName() {
        return requesterName;
    }

    public String getRequesterEmail() {
        return requesterEmail;
    }

    public String getReason() {
        return reason;
    }

    public AdminDeletionStatus getStatus() {
        return status;
    }

    public Long getReviewedByUserId() {
        return reviewedByUserId;
    }

    public String getReviewNote() {
        return reviewNote;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public void approve(Long reviewerUserId, String note, Instant now) {
        this.status = AdminDeletionStatus.APPROVED;
        this.reviewedByUserId = reviewerUserId;
        this.reviewNote = note;
        this.reviewedAt = now;
        this.requesterName = "Deleted College Admin #" + this.requesterUserId;
        this.requesterEmail = "deleted-user-" + this.requesterUserId + "@deleted.looptask.local";
    }

    public void reject(Long reviewerUserId, String note, Instant now) {
        this.status = AdminDeletionStatus.REJECTED;
        this.reviewedByUserId = reviewerUserId;
        this.reviewNote = note;
        this.reviewedAt = now;
    }
}
