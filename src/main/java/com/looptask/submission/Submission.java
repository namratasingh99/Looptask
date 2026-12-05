package com.looptask.submission;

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

import java.time.Instant;

/**
 * Versioned work deliverable submitted by a student freelancer on an active project.
 */
@Entity
@Table(name = "submissions")
public class Submission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(name = "submitted_by_user_id", nullable = false)
    private Long submittedByUserId;

    @Column(name = "version_number", nullable = false)
    private int versionNumber;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "summary", nullable = false, columnDefinition = "TEXT")
    private String summary;

    @Column(name = "completed_work", columnDefinition = "TEXT")
    private String completedWork;

    @Column(name = "remaining_work", columnDefinition = "TEXT")
    private String remainingWork;

    @Column(name = "deliverable_url", length = 500)
    private String deliverableUrl;

    @Column(name = "demo_url", length = 500)
    private String demoUrl;

    @Column(name = "attachment_url", length = 500)
    private String attachmentUrl;

    @Column(name = "approved_progress_percentage")
    private Integer approvedProgressPercentage;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private SubmissionStatus status = SubmissionStatus.PENDING_REVIEW;

    @Column(name = "review_feedback", columnDefinition = "TEXT")
    private String reviewFeedback;

    @Column(name = "reviewed_by_user_id")
    private Long reviewedByUserId;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Submission() {
    }

    public Submission(
            Long projectId,
            Long submittedByUserId,
            int versionNumber,
            String summary,
            String deliverableUrl,
            String attachmentUrl
    ) {
        this(projectId, submittedByUserId, versionNumber,
                "Work Update v" + versionNumber, summary, null, null,
                deliverableUrl, null, attachmentUrl);
    }

    public Submission(
            Long projectId,
            Long submittedByUserId,
            int versionNumber,
            String title,
            String summary,
            String completedWork,
            String remainingWork,
            String deliverableUrl,
            String demoUrl,
            String attachmentUrl
    ) {
        this.projectId = projectId;
        this.submittedByUserId = submittedByUserId;
        this.versionNumber = versionNumber;
        this.title = title;
        this.summary = summary;
        this.completedWork = completedWork;
        this.remainingWork = remainingWork;
        this.deliverableUrl = deliverableUrl;
        this.demoUrl = demoUrl;
        this.attachmentUrl = attachmentUrl;
        this.status = SubmissionStatus.PENDING_REVIEW;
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

    public Long getSubmittedByUserId() {
        return submittedByUserId;
    }

    public int getVersionNumber() {
        return versionNumber;
    }

    public String getTitle() {
        return title;
    }

    public String getSummary() {
        return summary;
    }

    public String getCompletedWork() {
        return completedWork;
    }

    public String getRemainingWork() {
        return remainingWork;
    }

    public String getDeliverableUrl() {
        return deliverableUrl;
    }

    public String getDemoUrl() {
        return demoUrl;
    }

    public String getAttachmentUrl() {
        return attachmentUrl;
    }

    public Integer getApprovedProgressPercentage() {
        return approvedProgressPercentage;
    }

    public SubmissionStatus getStatus() {
        return status;
    }

    public String getReviewFeedback() {
        return reviewFeedback;
    }

    public Long getReviewedByUserId() {
        return reviewedByUserId;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void requestRevision(Long reviewerUserId, String feedback, Instant now) {
        if (this.status != SubmissionStatus.PENDING_REVIEW) {
            throw new BusinessException("Only PENDING_REVIEW submissions can be sent back for revision.",
                    HttpStatus.CONFLICT);
        }
        this.status = SubmissionStatus.REVISION_REQUESTED;
        this.reviewedByUserId = reviewerUserId;
        this.reviewFeedback = feedback;
        this.reviewedAt = now;
    }

    public void approve(Long reviewerUserId, Integer approvedProgressPercentage, String feedback, Instant now) {
        if (this.status != SubmissionStatus.PENDING_REVIEW) {
            throw new BusinessException("Only PENDING_REVIEW submissions can be approved.", HttpStatus.CONFLICT);
        }
        this.status = SubmissionStatus.APPROVED;
        this.approvedProgressPercentage = approvedProgressPercentage;
        this.reviewedByUserId = reviewerUserId;
        this.reviewFeedback = feedback;
        this.reviewedAt = now;
    }

    public void reject(Long reviewerUserId, String reason, Instant now) {
        if (this.status != SubmissionStatus.PENDING_REVIEW) {
            throw new BusinessException("Only PENDING_REVIEW submissions can be rejected.", HttpStatus.CONFLICT);
        }
        this.status = SubmissionStatus.REJECTED;
        this.reviewedByUserId = reviewerUserId;
        this.reviewFeedback = reason;
        this.reviewedAt = now;
    }
}
