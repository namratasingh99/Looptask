package com.looptask.project;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Immutable audit record capturing each task-creator-approved project progress update.
 */
@Entity
@Table(name = "project_progress_history")
public class ProjectProgressHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(name = "submission_id")
    private Long submissionId;

    @Column(name = "approved_by_user_id", nullable = false)
    private Long approvedByUserId;

    @Column(name = "previous_percentage", nullable = false)
    private int previousPercentage;

    @Column(name = "new_percentage", nullable = false)
    private int newPercentage;

    @Column(name = "note", length = 1000)
    private String note;

    @Column(name = "approved_at", nullable = false, updatable = false)
    private Instant approvedAt;

    protected ProjectProgressHistory() {
    }

    public ProjectProgressHistory(
            Long projectId,
            Long submissionId,
            Long approvedByUserId,
            int previousPercentage,
            int newPercentage,
            String note,
            Instant approvedAt
    ) {
        this.projectId = projectId;
        this.submissionId = submissionId;
        this.approvedByUserId = approvedByUserId;
        this.previousPercentage = previousPercentage;
        this.newPercentage = newPercentage;
        this.note = note;
        this.approvedAt = approvedAt != null ? approvedAt : Instant.now();
    }

    @PrePersist
    void onCreate() {
        if (this.approvedAt == null) {
            this.approvedAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Long getProjectId() {
        return projectId;
    }

    public Long getSubmissionId() {
        return submissionId;
    }

    public Long getApprovedByUserId() {
        return approvedByUserId;
    }

    public int getPreviousPercentage() {
        return previousPercentage;
    }

    public int getNewPercentage() {
        return newPercentage;
    }

    public String getNote() {
        return note;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }
}
