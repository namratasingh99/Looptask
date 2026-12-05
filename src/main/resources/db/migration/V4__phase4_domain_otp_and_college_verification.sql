-- Phase 3 Improvement: Domain-based email OTP auto-verification, manual fallback,
-- student verification history, revocation support, and G.L. Bajaj seed data.
-- Target: MySQL 9.x (InnoDB, utf8mb4_unicode_ci)

ALTER TABLE student_profiles
    DROP CHECK chk_student_profiles_college_status;

ALTER TABLE student_profiles
    ADD COLUMN verification_method VARCHAR(20) NULL AFTER college_verification_status,
    ADD COLUMN manual_fallback_requested BOOLEAN NOT NULL DEFAULT FALSE AFTER verification_note,
    ADD COLUMN revoked_from_college_id BIGINT NULL AFTER manual_fallback_requested,
    ADD COLUMN revoked_by BIGINT NULL AFTER revoked_from_college_id,
    ADD COLUMN revoked_at DATETIME(6) NULL AFTER revoked_by,
    ADD COLUMN revocation_reason VARCHAR(500) NULL AFTER revoked_at,
    ADD CONSTRAINT chk_student_profiles_college_status CHECK (
        college_verification_status IN ('PENDING', 'VERIFIED', 'REJECTED', 'REVOKED')
    ),
    ADD CONSTRAINT chk_student_profiles_verification_method CHECK (
        verification_method IS NULL OR verification_method IN ('EMAIL_OTP', 'MANUAL_ADMIN')
    ),
    ADD CONSTRAINT fk_student_profiles_revoked_college FOREIGN KEY (revoked_from_college_id) REFERENCES colleges (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    ADD CONSTRAINT fk_student_profiles_revoked_by FOREIGN KEY (revoked_by) REFERENCES users (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT;

CREATE INDEX idx_student_profiles_method_status
    ON student_profiles (college_verification_status, verification_method);
CREATE INDEX idx_student_profiles_revoked_college
    ON student_profiles (revoked_from_college_id, college_verification_status);

CREATE TABLE college_email_otps (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    college_id BIGINT NOT NULL,
    email VARCHAR(255) NOT NULL,
    otp_salt VARCHAR(32) NOT NULL,
    otp_hash VARCHAR(64) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 5,
    expires_at DATETIME(6) NOT NULL,
    resend_available_at DATETIME(6) NOT NULL,
    consumed_at DATETIME(6) NULL,
    invalidated_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_college_otps_user FOREIGN KEY (user_id) REFERENCES users (id)
        ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_college_otps_college FOREIGN KEY (college_id) REFERENCES colleges (id)
        ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_college_otps_user_college_created
    ON college_email_otps (user_id, college_id, created_at DESC);
CREATE INDEX idx_college_otps_expires_at
    ON college_email_otps (expires_at);

CREATE TABLE college_verification_history (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_user_id BIGINT NOT NULL,
    college_id BIGINT NOT NULL,
    action VARCHAR(40) NOT NULL,
    verification_method VARCHAR(20) NULL,
    actor_user_id BIGINT NULL,
    reason VARCHAR(500) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_cvh_student FOREIGN KEY (student_user_id) REFERENCES users (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_cvh_college FOREIGN KEY (college_id) REFERENCES colleges (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_cvh_actor FOREIGN KEY (actor_user_id) REFERENCES users (id)
        ON DELETE SET NULL ON UPDATE RESTRICT,
    CONSTRAINT chk_cvh_action CHECK (
        action IN (
            'REQUESTED',
            'OTP_SENT',
            'AUTO_VERIFIED_OTP',
            'MANUAL_FALLBACK_REQUESTED',
            'MANUALLY_APPROVED',
            'REJECTED',
            'REVOKED'
        )
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_cvh_college_created ON college_verification_history (college_id, created_at DESC);
CREATE INDEX idx_cvh_student_created ON college_verification_history (student_user_id, created_at DESC);

INSERT INTO colleges (name, code, email_domain, city, state, status)
SELECT 'G.L. Bajaj Institute of Technology & Management', 'GLBITM', 'glbitm.ac.in', 'Greater Noida', 'Uttar Pradesh', 'ACTIVE'
WHERE NOT EXISTS (
    SELECT 1 FROM colleges WHERE code = 'GLBITM' OR LOWER(email_domain) = 'glbitm.ac.in'
);

