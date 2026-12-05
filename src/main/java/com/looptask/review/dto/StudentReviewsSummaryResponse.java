package com.looptask.review.dto;

import com.looptask.common.PageResponse;

/**
 * Aggregated rating summary and paginated reviews received by a student.
 */
public record StudentReviewsSummaryResponse(
        double averageRating,
        long reviewCount,
        PageResponse<ReviewResponse> reviews
) {
}
