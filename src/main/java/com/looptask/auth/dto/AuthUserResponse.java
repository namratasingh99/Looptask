package com.looptask.auth.dto;

import com.looptask.student.CollegeVerificationStatus;
import com.looptask.student.VerificationMethod;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;

import java.time.Instant;

/**
 * Safe representation of the currently authenticated user returned by auth endpoints.
 * Never includes password hashes, session IDs, or OTP codes.
 */
public record AuthUserResponse(
        Long id,
        String fullName,
        String email,
        Role role,
        AccountStatus accountStatus,
        boolean emailVerified,
        Long collegeId,
        String collegeName,
        CollegeVerificationStatus collegeVerificationStatus,
        VerificationMethod verificationMethod,
        boolean otpEligible,
        boolean manualFallbackRequested,
        String verificationNote,
        String revocationReason,
        Instant otpExpiresAt,
        Instant otpResendAvailableAt,
        Boolean verificationEmailSent,
        String emailDeliveryNotice
) {
    public AuthUserResponse(
            Long id,
            String fullName,
            String email,
            Role role,
            AccountStatus accountStatus,
            boolean emailVerified,
            Long collegeId,
            String collegeName,
            CollegeVerificationStatus collegeVerificationStatus,
            VerificationMethod verificationMethod,
            boolean otpEligible,
            boolean manualFallbackRequested,
            String verificationNote,
            String revocationReason
    ) {
        this(id, fullName, email, role, accountStatus, emailVerified, collegeId, collegeName,
                collegeVerificationStatus, verificationMethod, otpEligible, manualFallbackRequested,
                verificationNote, revocationReason, null, null, null, null);
    }

    public AuthUserResponse(
            Long id,
            String fullName,
            String email,
            Role role,
            AccountStatus accountStatus,
            boolean emailVerified,
            Long collegeId,
            String collegeName,
            CollegeVerificationStatus collegeVerificationStatus,
            VerificationMethod verificationMethod,
            boolean otpEligible,
            boolean manualFallbackRequested,
            String verificationNote,
            String revocationReason,
            Instant otpExpiresAt,
            Instant otpResendAvailableAt
    ) {
        this(id, fullName, email, role, accountStatus, emailVerified, collegeId, collegeName,
                collegeVerificationStatus, verificationMethod, otpEligible, manualFallbackRequested,
                verificationNote, revocationReason, otpExpiresAt, otpResendAvailableAt, null, null);
    }

    public AuthUserResponse withEmailDeliveryStatus(boolean sent, String notice) {
        return new AuthUserResponse(
                id, fullName, email, role, accountStatus, emailVerified, collegeId, collegeName,
                collegeVerificationStatus, verificationMethod, otpEligible, manualFallbackRequested,
                verificationNote, revocationReason, otpExpiresAt, otpResendAvailableAt, sent, notice
        );
    }
}
