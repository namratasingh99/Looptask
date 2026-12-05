-- Phase 3: Student verification metadata, College Admin invitations, and immutable audit logs.
-- Target: MySQL 9.x (InnoDB, utf8mb4_unicode_ci)

ALTER TABLE student_profiles
    ADD COLUMN verified_by BIGINT NULL AFTER college_verification_status,
    ADD COLUMN verified_at DATETIME(6) NULL AFTER verified_by,
    ADD COLUMN verification_note VARCHAR(500) NULL AFTER verified_at,
    ADD CONSTRAINT fk_student_profiles_verified_by FOREIGN KEY (verified_by) REFERENCES users (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT;

ALTER TABLE verification_tokens
    DROP CHECK chk_verification_tokens_type;

ALTER TABLE verification_tokens
    MODIFY COLUMN user_id BIGINT NULL,
    ADD COLUMN target_email VARCHAR(255) NULL AFTER token_type,
    ADD COLUMN target_full_name VARCHAR(120) NULL AFTER target_email,
    ADD COLUMN target_college_id BIGINT NULL AFTER target_full_name,
    ADD CONSTRAINT chk_verification_tokens_type CHECK (token_type IN ('EMAIL_VERIFICATION', 'COLLEGE_ADMIN_INVITE')),
    ADD CONSTRAINT fk_verification_tokens_college FOREIGN KEY (target_college_id) REFERENCES colleges (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT;

CREATE INDEX idx_verification_tokens_target_email ON verification_tokens (target_email, token_type);

CREATE TABLE audit_logs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    actor_id BIGINT NULL,
    actor_role VARCHAR(30) NULL,
    action VARCHAR(60) NOT NULL,
    target_type VARCHAR(40) NULL,
    target_id BIGINT NULL,
    college_id BIGINT NULL,
    ip_address VARCHAR(45) NULL,
    details JSON NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_audit_logs_actor FOREIGN KEY (actor_id) REFERENCES users (id)
        ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_audit_logs_created_at ON audit_logs (created_at DESC);
CREATE INDEX idx_audit_logs_actor_id ON audit_logs (actor_id);
CREATE INDEX idx_audit_logs_college_id ON audit_logs (college_id);

