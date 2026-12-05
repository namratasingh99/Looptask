-- Support single-use password reset tokens in verification_tokens without modifying V1-V12.
ALTER TABLE verification_tokens
    DROP CHECK chk_verification_tokens_type;

ALTER TABLE verification_tokens
    ADD CONSTRAINT chk_verification_tokens_type CHECK (
        token_type IN ('EMAIL_VERIFICATION', 'COLLEGE_ADMIN_INVITE', 'PASSWORD_RESET')
    );
