package com.looptask.review.dto;

import com.looptask.review.Review;

import java.time.Instant;

/**
 * Public-safe review entry for a completed student freelance project.
 */
public record ReviewResponse(
        Long id,
        Long projectId,
        String projectTitle,
        Long reviewerUserId,
        String reviewerName,
        Long revieweeUserId,
        String revieweeName,
        int rating,
        String comment,
        Instant createdAt
) {
    public static ReviewResponse from(
            Review review,
            String projectTitle,
            String reviewerName,
            String revieweeName
    ) {
        return new ReviewResponse(
                review.getId(),
                review.getProjectId(),
                projectTitle,
                review.getReviewerUserId(),
                reviewerName,
                review.getRevieweeUserId(),
                revieweeName,
                review.getRating(),
                review.getComment(),
                review.getCreatedAt()
        );
    }
}
