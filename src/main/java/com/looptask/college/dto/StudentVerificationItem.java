package com.looptask.college.dto;

import com.looptask.student.CollegeVerificationStatus;
import com.looptask.student.StudentProfile;
import com.looptask.student.VerificationMethod;
import com.looptask.user.AccountStatus;
import com.looptask.user.User;

import java.time.Instant;

/**
 * Student summary returned to College Admin and Super Admin management consoles.
 */
public record StudentVerificationItem(
        Long userId,
        String fullName,
        String email,
        Long collegeId,
        String requestedCollegeName,
        boolean emailVerified,
        AccountStatus accountStatus,
        CollegeVerificationStatus collegeVerificationStatus,
        VerificationMethod verificationMethod,
        boolean manualFallbackRequested,
        String verificationNote,
        Instant verifiedAt,
        String revocationReason,
        Instant revokedAt,
        Instant registeredAt
) {
    public static StudentVerificationItem from(StudentProfile profile) {
        User user = profile.getUser();
        return new StudentVerificationItem(
                profile.getUserId(),
                profile.getFullName(),
                user.getEmail(),
                user.getCollegeId(),
                profile.getRequestedCollegeName(),
                user.isEmailVerified(),
                user.getAccountStatus(),
                profile.getCollegeVerificationStatus(),
                profile.getVerificationMethod(),
                profile.isManualFallbackRequested(),
                profile.getVerificationNote(),
                profile.getVerifiedAt(),
                profile.getRevocationReason(),
                profile.getRevokedAt(),
                profile.getCreatedAt()
        );
    }
}
