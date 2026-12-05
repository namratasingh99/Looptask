package com.looptask.college;

import com.looptask.student.VerificationMethod;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Append-only verification history entry per student and college.
 */
@Entity
@Table(name = "college_verification_history")
public class CollegeVerificationHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_user_id", nullable = false)
    private Long studentUserId;

    @Column(name = "college_id", nullable = false)
    private Long collegeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 40)
    private CollegeVerificationAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_method", length = 20)
    private VerificationMethod verificationMethod;

    @Column(name = "actor_user_id")
    private Long actorUserId;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CollegeVerificationHistory() {
    }

    public CollegeVerificationHistory(
            Long studentUserId,
            Long collegeId,
            CollegeVerificationAction action,
            VerificationMethod verificationMethod,
            Long actorUserId,
            String reason
    ) {
        this.studentUserId = studentUserId;
        this.collegeId = collegeId;
        this.action = action;
        this.verificationMethod = verificationMethod;
        this.actorUserId = actorUserId;
        this.reason = reason;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getStudentUserId() {
        return studentUserId;
    }

    public Long getCollegeId() {
        return collegeId;
    }

    public CollegeVerificationAction getAction() {
        return action;
    }

    public VerificationMethod getVerificationMethod() {
        return verificationMethod;
    }

    public Long getActorUserId() {
        return actorUserId;
    }

    public String getReason() {
        return reason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

