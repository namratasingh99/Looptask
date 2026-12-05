package com.looptask.college;

/**
 * Lifecycle events recorded for every student's college verification journey.
 */
public enum CollegeVerificationAction {
    REQUESTED,
    OTP_SENT,
    AUTO_VERIFIED_OTP,
    MANUAL_FALLBACK_REQUESTED,
    MANUALLY_APPROVED,
    REJECTED,
    REVOKED
}

