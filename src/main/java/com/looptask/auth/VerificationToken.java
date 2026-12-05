package com.looptask.auth;

import com.looptask.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Stores SHA-256 hashes of single-use email verification and College Admin invitation tokens.
 */
@Entity
@Table(name = "verification_tokens")
public class VerificationToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "token_type", nullable = false, length = 30)
    private TokenType tokenType;

    @Column(name = "target_email", length = 255)
    private String targetEmail;

    @Column(name = "target_full_name", length = 120)
    private String targetFullName;

    @Column(name = "target_college_id")
    private Long targetCollegeId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected VerificationToken() {
    }

    public VerificationToken(User user, String tokenHash, TokenType tokenType, Instant expiresAt) {
        this.user = user;
        this.tokenHash = tokenHash;
        this.tokenType = tokenType;
        this.expiresAt = expiresAt;
    }

    public static VerificationToken collegeAdminInvite(
            String tokenHash,
            String targetEmail,
            String targetFullName,
            Long targetCollegeId,
            Instant expiresAt
    ) {
        VerificationToken token = new VerificationToken();
        token.tokenHash = tokenHash;
        token.tokenType = TokenType.COLLEGE_ADMIN_INVITE;
        token.targetEmail = targetEmail;
        token.targetFullName = targetFullName;
        token.targetCollegeId = targetCollegeId;
        token.expiresAt = expiresAt;
        return token;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public TokenType getTokenType() {
        return tokenType;
    }

    public String getTargetEmail() {
        return targetEmail;
    }

    public String getTargetFullName() {
        return targetFullName;
    }

    public Long getTargetCollegeId() {
        return targetCollegeId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getUsedAt() {
        return usedAt;
    }

    public boolean isUsed() {
        return this.usedAt != null;
    }

    public boolean isExpiredAt(Instant now) {
        return !this.expiresAt.isAfter(now);
    }

    public void markUsed(Instant now) {
        this.usedAt = now;
    }

    public void attachUser(User user) {
        this.user = user;
    }
}
