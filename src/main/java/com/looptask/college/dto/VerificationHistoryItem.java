package com.looptask.college.dto;

import com.looptask.college.CollegeVerificationAction;
import com.looptask.college.CollegeVerificationHistory;
import com.looptask.student.VerificationMethod;

import java.time.Instant;

/**
 * Verification timeline event returned to College Admins and students.
 */
public record VerificationHistoryItem(
        Long id,
        Long studentUserId,
        Long collegeId,
        CollegeVerificationAction action,
        VerificationMethod verificationMethod,
        Long actorUserId,
        String reason,
        Instant createdAt
) {
    public static VerificationHistoryItem from(CollegeVerificationHistory history) {
        return new VerificationHistoryItem(
                history.getId(),
                history.getStudentUserId(),
                history.getCollegeId(),
                history.getAction(),
                history.getVerificationMethod(),
                history.getActorUserId(),
                history.getReason(),
                history.getCreatedAt()
        );
    }
}
