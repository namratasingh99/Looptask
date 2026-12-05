package com.looptask.college.dto;

import com.looptask.college.College;
import com.looptask.college.CollegeStatus;

/**
 * College-wise student verification statistics for the Super Admin dashboard.
 */
public record CollegeStatsResponse(
        Long collegeId,
        String collegeName,
        String collegeCode,
        String emailDomain,
        CollegeStatus status,
        long totalStudents,
        long autoVerifiedCount,
        long manualVerifiedCount,
        long pendingCount,
        long rejectedCount,
        long revokedCount
) {
    public static CollegeStatsResponse of(
            College college,
            long totalStudents,
            long autoVerifiedCount,
            long manualVerifiedCount,
            long pendingCount,
            long rejectedCount,
            long revokedCount
    ) {
        return new CollegeStatsResponse(
                college.getId(),
                college.getName(),
                college.getCode(),
                college.getEmailDomain(),
                college.getStatus(),
                totalStudents,
                autoVerifiedCount,
                manualVerifiedCount,
                pendingCount,
                rejectedCount,
                revokedCount
        );
    }
}

