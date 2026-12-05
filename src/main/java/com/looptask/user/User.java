package com.looptask.user;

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
 * Core authentication and authority record mapped to the {@code users} table.
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "email", nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private Role role;

    @Column(name = "college_id")
    private Long collegeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 20)
    private AccountStatus accountStatus = AccountStatus.PENDING_EMAIL;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified = false;

    @Column(name = "mfa_enabled", nullable = false)
    private boolean mfaEnabled = false;

    @Column(name = "mfa_secret_encrypted", length = 255)
    private String mfaSecretEncrypted;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts = 0;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected User() {
    }

    public User(String email, String passwordHash, Role role, Long collegeId) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.collegeId = collegeId;
        this.accountStatus = AccountStatus.PENDING_EMAIL;
        this.emailVerified = false;
        this.mfaEnabled = false;
        this.failedLoginAttempts = 0;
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

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public Long getCollegeId() {
        return collegeId;
    }

    public AccountStatus getAccountStatus() {
        return accountStatus;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public boolean isMfaEnabled() {
        return mfaEnabled;
    }

    public String getMfaSecretEncrypted() {
        return mfaSecretEncrypted;
    }

    public int getFailedLoginAttempts() {
        return failedLoginAttempts;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void markEmailVerified() {
        this.emailVerified = true;
        if (this.accountStatus == AccountStatus.PENDING_EMAIL) {
            this.accountStatus = AccountStatus.ACTIVE;
        }
    }

    public void recordFailedLogin(int maxAttempts, long lockMinutes, Instant now) {
        this.failedLoginAttempts += 1;
        if (this.failedLoginAttempts >= maxAttempts) {
            this.lockedUntil = now.plusSeconds(lockMinutes * 60);
        }
    }

    public void recordSuccessfulLogin(Instant now) {
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
        this.lastLoginAt = now;
    }

    public boolean isLockedAt(Instant now) {
        return this.lockedUntil != null && this.lockedUntil.isAfter(now);
    }

    public void assignCollegeId(Long collegeId) {
        if (this.role == Role.SUPER_ADMIN) {
            throw new IllegalStateException("Super Admin accounts cannot be assigned to a college.");
        }
        this.collegeId = collegeId;
    }

    public void updatePasswordHash(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
    }

    public void suspendAccount() {
        this.accountStatus = AccountStatus.SUSPENDED;
    }

    public void restoreActiveAccess() {
        if (this.accountStatus == AccountStatus.SUSPENDED) {
            this.accountStatus = AccountStatus.ACTIVE;
            this.failedLoginAttempts = 0;
            this.lockedUntil = null;
        }
    }

    public void markDeletedAndAnonymize(String anonymizedEmail, String scrambledPasswordHash, Instant now) {
        this.email = anonymizedEmail;
        this.passwordHash = scrambledPasswordHash;
        this.accountStatus = AccountStatus.DELETED;
        this.emailVerified = false;
        this.mfaEnabled = false;
        this.mfaSecretEncrypted = null;
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
        this.deletedAt = now;
    }
}

