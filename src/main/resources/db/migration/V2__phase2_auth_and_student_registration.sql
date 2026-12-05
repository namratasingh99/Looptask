-- Phase 2: Support pending student college verification, student registration profiles,
-- and hashed single-use email verification tokens.
-- Target: MySQL 9.x (InnoDB, utf8mb4_unicode_ci)

-- Allow STUDENT accounts to register with college_id NULL while their college match/verification is pending,
-- while still enforcing strict rules for SUPER_ADMIN (NULL) and COLLEGE_ADMIN (NOT NULL).
ALTER TABLE users DROP CHECK chk_users_role_college;

ALTER TABLE users
    ADD CONSTRAINT chk_users_role_college CHECK (
        (role = 'SUPER_ADMIN' AND college_id IS NULL) OR
        (role = 'COLLEGE_ADMIN' AND college_id IS NOT NULL) OR
        (role = 'STUDENT')
    );

CREATE TABLE student_profiles (
    user_id BIGINT NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    requested_college_name VARCHAR(180) NOT NULL,
    college_verification_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (user_id),
    CONSTRAINT fk_student_profiles_user FOREIGN KEY (user_id) REFERENCES users (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_student_profiles_college_status CHECK (
        college_verification_status IN ('PENDING', 'VERIFIED', 'REJECTED')
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_student_profiles_college_status ON student_profiles (college_verification_status);

CREATE TABLE verification_tokens (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    token_type VARCHAR(30) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    used_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_verification_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_verification_tokens_user FOREIGN KEY (user_id) REFERENCES users (id)
        ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT chk_verification_tokens_type CHECK (token_type IN ('EMAIL_VERIFICATION'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_verification_tokens_user_type ON verification_tokens (user_id, token_type);
CREATE INDEX idx_verification_tokens_expires_at ON verification_tokens (expires_at);

