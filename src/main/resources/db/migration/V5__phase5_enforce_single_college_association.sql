-- Enforce single-college association and verification-state consistency at the database level
-- without adding duplicate columns or extra tables.
-- Target: MySQL 9.x

-- Backfill any legacy Phase 3 manually verified rows that predated V4's verification_method column.
UPDATE student_profiles
SET verification_method = 'MANUAL_ADMIN'
WHERE college_verification_status = 'VERIFIED'
  AND verification_method IS NULL;

ALTER TABLE student_profiles
    ADD CONSTRAINT chk_student_profiles_state_consistency CHECK (
        (college_verification_status = 'VERIFIED' AND verification_method IS NOT NULL) OR
        (college_verification_status <> 'VERIFIED' AND verification_method IS NULL)
    );

