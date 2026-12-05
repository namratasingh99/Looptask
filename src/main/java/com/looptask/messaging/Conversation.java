package com.looptask.messaging;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Private two-party messaging thread between students, optionally linked to a task or project.
 */
@Entity
@Table(name = "conversations")
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "participant_low_user_id", nullable = false)
    private Long participantLowUserId;

    @Column(name = "participant_high_user_id", nullable = false)
    private Long participantHighUserId;

    @Column(name = "task_id")
    private Long taskId;

    @Column(name = "project_id")
    private Long projectId;

    @Column(name = "context_key", nullable = false, length = 64)
    private String contextKey;

    @Column(name = "last_message_at")
    private Instant lastMessageAt;

    @Column(name = "last_message_preview", length = 200)
    private String lastMessagePreview;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Conversation() {
    }

    public Conversation(
            Long userA,
            Long userB,
            Long taskId,
            Long projectId,
            String contextKey
    ) {
        this.participantLowUserId = Math.min(userA, userB);
        this.participantHighUserId = Math.max(userA, userB);
        this.taskId = taskId;
        this.projectId = projectId;
        this.contextKey = contextKey;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getParticipantLowUserId() {
        return participantLowUserId;
    }

    public Long getParticipantHighUserId() {
        return participantHighUserId;
    }

    public Long getTaskId() {
        return taskId;
    }

    public Long getProjectId() {
        return projectId;
    }

    public String getContextKey() {
        return contextKey;
    }

    public Instant getLastMessageAt() {
        return lastMessageAt;
    }

    public String getLastMessagePreview() {
        return lastMessagePreview;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isParticipant(Long userId) {
        return participantLowUserId.equals(userId) || participantHighUserId.equals(userId);
    }

    public Long getOtherParticipantId(Long userId) {
        return participantLowUserId.equals(userId) ? participantHighUserId : participantLowUserId;
    }

    public void recordMessage(String content, Instant sentAt) {
        this.lastMessageAt = sentAt;
        if (content != null) {
            this.lastMessagePreview = content.length() > 200 ? content.substring(0, 197) + "..." : content;
        }
    }
}
