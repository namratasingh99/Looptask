package com.looptask.project;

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
 * Active freelance engagement created when a task creator accepts a student application.
 */
@Entity
@Table(name = "projects")
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_id", nullable = false, unique = true)
    private Long taskId;

    @Column(name = "application_id", nullable = false, unique = true)
    private Long applicationId;

    @Column(name = "creator_user_id", nullable = false)
    private Long creatorUserId;

    @Column(name = "freelancer_user_id", nullable = false)
    private Long freelancerUserId;

    @Column(name = "college_id", nullable = false)
    private Long collegeId;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "agreed_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal agreedAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ProjectStatus status = ProjectStatus.IN_PROGRESS;

    @Column(name = "progress_percentage", nullable = false)
    private int progressPercentage = 0;

    @Column(name = "progress_note", length = 500)
    private String progressNote;

    @Column(name = "deadline")
    private Instant deadline;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "last_approved_submission_id")
    private Long lastApprovedSubmissionId;

    @Column(name = "progress_approved_by_user_id")
    private Long progressApprovedByUserId;

    @Column(name = "progress_approved_at")
    private Instant progressApprovedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Project() {
    }

    public Project(
            Long taskId,
            Long applicationId,
            Long creatorUserId,
            Long freelancerUserId,
            Long collegeId,
            String title,
            BigDecimal agreedAmount,
            Instant deadline,
            Instant startedAt
    ) {
        this.taskId = taskId;
        this.applicationId = applicationId;
        this.creatorUserId = creatorUserId;
        this.freelancerUserId = freelancerUserId;
        this.collegeId = collegeId;
        this.title = title;
        this.agreedAmount = agreedAmount;
        this.deadline = deadline;
        this.status = ProjectStatus.IN_PROGRESS;
        this.progressPercentage = 0;
        this.startedAt = startedAt != null ? startedAt : Instant.now();
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.startedAt == null) {
            this.startedAt = now;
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

    public Long getTaskId() {
        return taskId;
    }

    public Long getApplicationId() {
        return applicationId;
    }

    public Long getCreatorUserId() {
        return creatorUserId;
    }

    public Long getFreelancerUserId() {
        return freelancerUserId;
    }

    public Long getCollegeId() {
        return collegeId;
    }

    public String getTitle() {
        return title;
    }

    public BigDecimal getAgreedAmount() {
        return agreedAmount;
    }

    public ProjectStatus getStatus() {
        return status;
    }

    public int getProgressPercentage() {
        return progressPercentage;
    }

    public String getProgressNote() {
        return progressNote;
    }

    public Instant getDeadline() {
        return deadline;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Long getLastApprovedSubmissionId() {
        return lastApprovedSubmissionId;
    }

    public Long getProgressApprovedByUserId() {
        return progressApprovedByUserId;
    }

    public Instant getProgressApprovedAt() {
        return progressApprovedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public boolean isParticipant(Long userId) {
        return creatorUserId.equals(userId) || freelancerUserId.equals(userId);
    }

    public void approveProgress(
            int approvedPercentage,
            Long submissionId,
            Long approverUserId,
            String note,
            boolean hasRemainingPendingReviews,
            Instant now
    ) {
        if (this.status == ProjectStatus.COMPLETED || this.status == ProjectStatus.CANCELLED) {
            throw new BusinessException("Progress cannot be updated on a completed or cancelled project.",
                    HttpStatus.CONFLICT);
        }
        if (approvedPercentage < 0 || approvedPercentage > 100) {
            throw new BusinessException("Progress percentage must be between 0 and 100.", HttpStatus.BAD_REQUEST);
        }
        this.progressPercentage = approvedPercentage;
        if (note != null) {
            this.progressNote = note;
        }
        this.lastApprovedSubmissionId = submissionId;
        this.progressApprovedByUserId = approverUserId;
        this.progressApprovedAt = now;
        this.status = hasRemainingPendingReviews ? ProjectStatus.SUBMITTED : ProjectStatus.IN_PROGRESS;
    }

    public void syncStatusAfterRejection(boolean hasRemainingPendingReviews) {
        if (this.status == ProjectStatus.COMPLETED || this.status == ProjectStatus.CANCELLED) {
            return;
        }
        this.status = hasRemainingPendingReviews ? ProjectStatus.SUBMITTED : ProjectStatus.IN_PROGRESS;
    }

    public void markSubmitted() {
        if (this.status == ProjectStatus.COMPLETED || this.status == ProjectStatus.CANCELLED) {
            throw new BusinessException("Work can only be submitted while the project is active.",
                    HttpStatus.CONFLICT);
        }
        this.status = ProjectStatus.SUBMITTED;
    }

    public void requestRevision(String note) {
        if (this.status == ProjectStatus.COMPLETED || this.status == ProjectStatus.CANCELLED) {
            throw new BusinessException("Revisions cannot be requested on a completed or cancelled project.",
                    HttpStatus.CONFLICT);
        }
        this.status = ProjectStatus.REVISION_REQUESTED;
        this.progressNote = note;
    }

    public void markCompleted(Instant now) {
        markCompleted(this.creatorUserId, this.lastApprovedSubmissionId, now);
    }

    public void markCompleted(Long approverUserId, Long finalSubmissionId, Instant now) {
        if (this.status == ProjectStatus.COMPLETED || this.status == ProjectStatus.CANCELLED) {
            throw new BusinessException("Completed or cancelled projects cannot be completed again.",
                    HttpStatus.CONFLICT);
        }
        this.status = ProjectStatus.COMPLETED;
        this.progressPercentage = 100;
        if (finalSubmissionId != null) {
            this.lastApprovedSubmissionId = finalSubmissionId;
        }
        this.progressApprovedByUserId = approverUserId;
        this.progressApprovedAt = now;
        this.completedAt = now;
    }

    public void cancel(String reason) {
        if (this.status == ProjectStatus.COMPLETED || this.status == ProjectStatus.CANCELLED) {
            throw new BusinessException("Completed or already cancelled projects cannot be cancelled.",
                    HttpStatus.CONFLICT);
        }
        this.status = ProjectStatus.CANCELLED;
        this.progressNote = reason;
    }
}
