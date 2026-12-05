ALTER TABLE projects
    ADD COLUMN last_approved_submission_id BIGINT NULL,
    ADD COLUMN progress_approved_by_user_id BIGINT NULL,
    ADD COLUMN progress_approved_at DATETIME(6) NULL,
    ADD CONSTRAINT fk_projects_progress_approver
        FOREIGN KEY (progress_approved_by_user_id) REFERENCES users (id) ON DELETE SET NULL;

ALTER TABLE submissions
    DROP CHECK chk_submissions_status;

ALTER TABLE submissions
    ADD COLUMN title VARCHAR(160) NOT NULL DEFAULT 'Work Evidence Update',
    ADD COLUMN completed_work TEXT NULL,
    ADD COLUMN remaining_work TEXT NULL,
    ADD COLUMN demo_url VARCHAR(500) NULL,
    ADD COLUMN approved_progress_percentage INT NULL,
    ADD CONSTRAINT chk_submissions_status
        CHECK (status IN ('PENDING_REVIEW', 'REVISION_REQUESTED', 'APPROVED', 'REJECTED')),
    ADD CONSTRAINT chk_submissions_approved_progress
        CHECK (approved_progress_percentage IS NULL OR (approved_progress_percentage >= 0 AND approved_progress_percentage <= 100));

CREATE TABLE submission_files (
    id BIGINT NOT NULL AUTO_INCREMENT,
    submission_id BIGINT NOT NULL,
    project_id BIGINT NOT NULL,
    uploaded_by_user_id BIGINT NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    stored_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(150) NOT NULL,
    file_size BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_submission_files_submission FOREIGN KEY (submission_id) REFERENCES submissions (id) ON DELETE CASCADE,
    CONSTRAINT fk_submission_files_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_submission_files_uploader FOREIGN KEY (uploaded_by_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_submission_files_size CHECK (file_size > 0),
    INDEX idx_submission_files_submission (submission_id),
    INDEX idx_submission_files_project (project_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE project_progress_history (
    id BIGINT NOT NULL AUTO_INCREMENT,
    project_id BIGINT NOT NULL,
    submission_id BIGINT NULL,
    approved_by_user_id BIGINT NOT NULL,
    previous_percentage INT NOT NULL,
    new_percentage INT NOT NULL,
    note VARCHAR(1000) NULL,
    approved_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_progress_history_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_progress_history_submission FOREIGN KEY (submission_id) REFERENCES submissions (id) ON DELETE SET NULL,
    CONSTRAINT fk_progress_history_approver FOREIGN KEY (approved_by_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_progress_history_prev CHECK (previous_percentage >= 0 AND previous_percentage <= 100),
    CONSTRAINT chk_progress_history_new CHECK (new_percentage >= 0 AND new_percentage <= 100),
    INDEX idx_progress_history_project_approved (project_id, approved_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
