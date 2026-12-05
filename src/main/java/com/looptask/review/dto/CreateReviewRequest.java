package com.looptask.review.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Review and rating submitted after project completion.
 */
public record CreateReviewRequest(
        @Min(value = 1, message = "Rating must be between 1 and 5.")
        @Max(value = 5, message = "Rating must be between 1 and 5.")
        int rating,

        @NotBlank(message = "Review feedback is required.")
        @Size(min = 5, max = 2000, message = "Review feedback must be between 5 and 2000 characters.")
        String comment
) {
}
