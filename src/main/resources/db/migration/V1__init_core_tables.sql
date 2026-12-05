-- Phase 1: Core institutional and account foundation tables for LoopTask.
-- Target: MySQL 9.x (InnoDB, utf8mb4_unicode_ci)

CREATE TABLE colleges (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(180) NOT NULL,
    code VARCHAR(32) NOT NULL,
    email_domain VARCHAR(120) NULL,
    city VARCHAR(100) NOT NULL,
    state VARCHAR(100) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_colleges_name UNIQUE (name),
    CONSTRAINT uq_colleges_code UNIQUE (code),
    CONSTRAINT chk_colleges_status CHECK (status IN ('PENDING', 'ACTIVE', 'SUSPENDED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_colleges_status ON colleges (status);
CREATE INDEX idx_colleges_email_domain ON colleges (email_domain);

CREATE TABLE users (
    id BIGINT NOT NULL AUTO_INCREMENT,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    college_id BIGINT NULL,
    account_status VARCHAR(20) NOT NULL DEFAULT 'PENDING_EMAIL',
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    mfa_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    mfa_secret_encrypted VARCHAR(255) NULL,
    failed_login_attempts INT NOT NULL DEFAULT 0,
    locked_until DATETIME(6) NULL,
    last_login_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT fk_users_college FOREIGN KEY (college_id) REFERENCES colleges (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_users_role CHECK (role IN ('SUPER_ADMIN', 'COLLEGE_ADMIN', 'STUDENT')),
    CONSTRAINT chk_users_account_status CHECK (account_status IN ('PENDING_EMAIL', 'ACTIVE', 'SUSPENDED')),
    CONSTRAINT chk_users_role_college CHECK (
        (role = 'SUPER_ADMIN' AND college_id IS NULL) OR
        (role IN ('COLLEGE_ADMIN', 'STUDENT') AND college_id IS NOT NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_users_college_id ON users (college_id);
CREATE INDEX idx_users_role_status ON users (role, account_status);

