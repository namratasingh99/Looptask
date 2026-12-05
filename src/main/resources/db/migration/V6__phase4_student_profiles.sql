-- Phase 4: Complete student profile attributes, public visibility toggle, and completion tracking.
-- Target: MySQL 9.x (InnoDB, utf8mb4_unicode_ci)

ALTER TABLE student_profiles
    ADD COLUMN profile_picture_url VARCHAR(500) NULL AFTER full_name,
    ADD COLUMN bio VARCHAR(1500) NULL AFTER profile_picture_url,
    ADD COLUMN course VARCHAR(120) NULL AFTER bio,
    ADD COLUMN branch VARCHAR(120) NULL AFTER course,
    ADD COLUMN graduation_year INT NULL AFTER branch,
    ADD COLUMN education_details VARCHAR(500) NULL AFTER graduation_year,
    ADD COLUMN github_url VARCHAR(500) NULL AFTER education_details,
    ADD COLUMN linkedin_url VARCHAR(500) NULL AFTER github_url,
    ADD COLUMN portfolio_url VARCHAR(500) NULL AFTER linkedin_url,
    ADD COLUMN projects_summary TEXT NULL AFTER portfolio_url,
    ADD COLUMN achievements TEXT NULL AFTER projects_summary,
    ADD COLUMN is_public BOOLEAN NOT NULL DEFAULT TRUE AFTER achievements,
    ADD COLUMN completion_percentage INT NOT NULL DEFAULT 10 AFTER is_public,
    ADD CONSTRAINT chk_student_profiles_grad_year CHECK (
        graduation_year IS NULL OR (graduation_year BETWEEN 2000 AND 2040)
    ),
    ADD CONSTRAINT chk_student_profiles_completion CHECK (
        completion_percentage BETWEEN 0 AND 100
    );

CREATE INDEX idx_student_profiles_public_name ON student_profiles (is_public, full_name);
