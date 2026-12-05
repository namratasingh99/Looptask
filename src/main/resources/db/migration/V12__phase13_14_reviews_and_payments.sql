CREATE TABLE reviews (
    id BIGINT NOT NULL AUTO_INCREMENT,
    project_id BIGINT NOT NULL,
    reviewer_user_id BIGINT NOT NULL,
    reviewee_user_id BIGINT NOT NULL,
    rating INT NOT NULL,
    comment TEXT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_reviews_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_reviews_reviewer FOREIGN KEY (reviewer_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reviews_reviewee FOREIGN KEY (reviewee_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT uq_reviews_project_reviewer UNIQUE (project_id, reviewer_user_id),
    CONSTRAINT chk_reviews_rating CHECK (rating >= 1 AND rating <= 5),
    INDEX idx_reviews_reviewee_created (reviewee_user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE payment_records (
    id BIGINT NOT NULL AUTO_INCREMENT,
    project_id BIGINT NOT NULL,
    payer_user_id BIGINT NOT NULL,
    payee_user_id BIGINT NOT NULL,
    agreed_amount DECIMAL(10, 2) NOT NULL,
    paid_amount DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    currency VARCHAR(10) NOT NULL DEFAULT 'INR',
    payment_method VARCHAR(30) NULL,
    reference_note VARCHAR(120) NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'UNPAID',
    payer_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    payer_confirmed_at DATETIME(6) NULL,
    payee_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    payee_confirmed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_payment_records_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_payment_records_payer FOREIGN KEY (payer_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_payment_records_payee FOREIGN KEY (payee_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT uq_payment_records_project UNIQUE (project_id),
    CONSTRAINT chk_payment_records_amounts CHECK (agreed_amount >= 0 AND paid_amount >= 0),
    CONSTRAINT chk_payment_records_status CHECK (
        status IN ('UNPAID', 'PARTIALLY_PAID', 'MARKED_PAID_BY_CREATOR', 'CONFIRMED_BY_BOTH', 'DISPUTED')
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE payment_milestones (
    id BIGINT NOT NULL AUTO_INCREMENT,
    payment_record_id BIGINT NOT NULL,
    title VARCHAR(140) NOT NULL,
    amount DECIMAL(10, 2) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    payer_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    payee_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    reference_note VARCHAR(120) NULL,
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_payment_milestones_record FOREIGN KEY (payment_record_id) REFERENCES payment_records (id) ON DELETE CASCADE,
    CONSTRAINT chk_payment_milestones_amount CHECK (amount >= 0),
    CONSTRAINT chk_payment_milestones_status CHECK (status IN ('PENDING', 'MARKED_PAID', 'CONFIRMED')),
    INDEX idx_payment_milestones_record (payment_record_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE payment_history (
    id BIGINT NOT NULL AUTO_INCREMENT,
    payment_record_id BIGINT NOT NULL,
    actor_user_id BIGINT NOT NULL,
    action VARCHAR(50) NOT NULL,
    amount DECIMAL(10, 2) NULL,
    reference_note VARCHAR(120) NULL,
    note VARCHAR(500) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_payment_history_record FOREIGN KEY (payment_record_id) REFERENCES payment_records (id) ON DELETE CASCADE,
    INDEX idx_payment_history_record_created (payment_record_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
