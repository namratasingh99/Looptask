package com.looptask.account.dto;

import com.looptask.account.AdminDeletionRequest;
import com.looptask.account.AdminDeletionStatus;

import java.time.Instant;

public record AdminDeletionRequestResponse(
        Long id,
        Long requesterUserId,
        String requesterName,
        String requesterEmail,
        Long collegeId,
        String collegeName,
        String reason,
        AdminDeletionStatus status,
        Long reviewedByUserId,
        String reviewNote,
        Instant requestedAt,
        Instant reviewedAt,
        long otherActiveAdminCount,
        String accountStatus
) {
    public static AdminDeletionRequestResponse from(
            AdminDeletionRequest request,
            String collegeName,
            long otherActiveAdminCount,
            String accountStatus
    ) {
        return new AdminDeletionRequestResponse(
                request.getId(),
                request.getRequesterUserId(),
                request.getRequesterName(),
                request.getRequesterEmail(),
                request.getCollegeId(),
                collegeName,
                request.getReason(),
                request.getStatus(),
                request.getReviewedByUserId(),
                request.getReviewNote(),
                request.getRequestedAt(),
                request.getReviewedAt(),
                otherActiveAdminCount,
                accountStatus
        );
    }
}
