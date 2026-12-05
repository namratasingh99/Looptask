-- Phase 15: Remove email-verification gating so existing PENDING_EMAIL students
-- become ACTIVE immediately while preserving all users, admins, colleges, and marketplace data.
-- Target: MySQL 9.x (InnoDB, utf8mb4_unicode_ci)

UPDATE users
SET account_status = 'ACTIVE',
    email_verified = TRUE
WHERE account_status = 'PENDING_EMAIL'
  AND role = 'STUDENT';

UPDATE verification_tokens
SET used_at = COALESCE(used_at, CURRENT_TIMESTAMP(6))
WHERE token_type IN ('EMAIL_VERIFICATION', 'PASSWORD_RESET')
  AND used_at IS NULL;
