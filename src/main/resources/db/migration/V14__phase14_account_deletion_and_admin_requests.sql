-- Phase 14: Support soft account deletion (DELETED status, deleted_at)
-- and controlled College Admin deletion requests with Super Admin approval.
-- Target: MySQL 9.x (InnoDB, utf8mb4_unicode_ci)

ALTER TABLE users
    DROP CHECK chk_users_account_status;

ALTER TABLE users
    ADD COLUMN deleted_at DATETIME(6) NULL AFTER last_login_at,
    ADD CONSTRAINT chk_users_account_status CHECK (
        account_status IN ('PENDING_EMAIL', 'ACTIVE', 'SUSPENDED', 'DELETED')
    );

CREATE TABLE admin_deletion_requests (
    id BIGINT NOT NULL AUTO_INCREMENT,
    requester_user_id BIGINT NOT NULL,
    college_id BIGINT NOT NULL,
    requester_name VARCHAR(120) NOT NULL,
    requester_email VARCHAR(255) NOT NULL,
    reason VARCHAR(500) NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    reviewed_by_user_id BIGINT NULL,
    review_note VARCHAR(500) NULL,
    requested_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    reviewed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_adr_requester FOREIGN KEY (requester_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_adr_college FOREIGN KEY (college_id) REFERENCES colleges (id) ON DELETE RESTRICT,
    CONSTRAINT fk_adr_reviewer FOREIGN KEY (reviewed_by_user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_adr_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    INDEX idx_adr_status_requested (status, requested_at DESC),
    INDEX idx_adr_requester_status (requester_user_id, status),
    INDEX idx_adr_college_status (college_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
