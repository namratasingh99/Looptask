CREATE TABLE tasks (
    id BIGINT NOT NULL AUTO_INCREMENT,
    creator_user_id BIGINT NOT NULL,
    college_id BIGINT NOT NULL,
    title VARCHAR(160) NOT NULL,
    description TEXT NOT NULL,
    category VARCHAR(40) NOT NULL,
    task_type VARCHAR(20) NOT NULL,
    budget_min DECIMAL(10, 2) NOT NULL,
    budget_max DECIMAL(10, 2) NULL,
    currency VARCHAR(10) NOT NULL DEFAULT 'INR',
    deadline DATETIME(6) NULL,
    visibility VARCHAR(20) NOT NULL DEFAULT 'ALL_COLLEGES',
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    attachment_url VARCHAR(500) NULL,
    application_count INT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_tasks_creator FOREIGN KEY (creator_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_tasks_college FOREIGN KEY (college_id) REFERENCES colleges (id) ON DELETE RESTRICT,
    CONSTRAINT chk_tasks_budget_min CHECK (budget_min >= 0),
    CONSTRAINT chk_tasks_budget_max CHECK (budget_max IS NULL OR budget_max >= budget_min),
    CONSTRAINT chk_tasks_visibility CHECK (visibility IN ('MY_COLLEGE', 'ALL_COLLEGES')),
    CONSTRAINT chk_tasks_type CHECK (task_type IN ('FIXED_PRICE', 'HOURLY')),
    CONSTRAINT chk_tasks_status CHECK (status IN ('OPEN', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED', 'CLOSED')),
    INDEX idx_tasks_status_visibility_created (status, visibility, created_at),
    INDEX idx_tasks_college_status (college_id, status),
    INDEX idx_tasks_creator (creator_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE task_skills (
    task_id BIGINT NOT NULL,
    skill_id BIGINT NOT NULL,
    PRIMARY KEY (task_id, skill_id),
    CONSTRAINT fk_task_skills_task FOREIGN KEY (task_id) REFERENCES tasks (id) ON DELETE CASCADE,
    CONSTRAINT fk_task_skills_skill FOREIGN KEY (skill_id) REFERENCES skills (id) ON DELETE CASCADE,
    INDEX idx_task_skills_skill (skill_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
