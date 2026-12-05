package com.looptask.college;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Salted SHA-256 hash of a 6-digit OTP sent to verify ownership of a college-domain email.
 */
@Entity
@Table(name = "college_email_otps")
public class CollegeEmailOtp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "college_id", nullable = false)
    private Long collegeId;

    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @Column(name = "otp_salt", nullable = false, length = 32)
    private String otpSalt;

    @Column(name = "otp_hash", nullable = false, length = 64)
    private String otpHash;

    @Column(name = "attempts", nullable = false)
    private int attempts = 0;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts = 5;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "resend_available_at", nullable = false)
    private Instant resendAvailableAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "invalidated_at")
    private Instant invalidatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CollegeEmailOtp() {
    }

    public CollegeEmailOtp(
            Long userId,
            Long collegeId,
            String email,
            String otpSalt,
            String otpHash,
            int maxAttempts,
            Instant expiresAt,
            Instant resendAvailableAt
    ) {
        this.userId = userId;
        this.collegeId = collegeId;
        this.email = email;
        this.otpSalt = otpSalt;
        this.otpHash = otpHash;
        this.maxAttempts = maxAttempts;
        this.expiresAt = expiresAt;
        this.resendAvailableAt = resendAvailableAt;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getCollegeId() {
        return collegeId;
    }

    public String getEmail() {
        return email;
    }

    public String getOtpSalt() {
        return otpSalt;
    }

    public String getOtpHash() {
        return otpHash;
    }

    public int getAttempts() {
        return attempts;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getResendAvailableAt() {
        return resendAvailableAt;
    }

    public Instant getConsumedAt() {
        return consumedAt;
    }

    public Instant getInvalidatedAt() {
        return invalidatedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isActiveAt(Instant now) {
        return consumedAt == null
                && invalidatedAt == null
                && expiresAt.isAfter(now)
                && attempts < maxAttempts;
    }

    public boolean isExpiredAt(Instant now) {
        return !expiresAt.isAfter(now);
    }

    public int incrementAttempts(Instant now) {
        this.attempts += 1;
        if (this.attempts >= this.maxAttempts) {
            this.invalidatedAt = now;
        }
        return this.attempts;
    }

    public void markConsumed(Instant now) {
        this.consumedAt = now;
    }

    public void invalidate(Instant now) {
        this.invalidatedAt = now;
    }
}

