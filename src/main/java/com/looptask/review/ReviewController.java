package com.looptask.review;

import com.looptask.common.ApiResponse;
import com.looptask.review.dto.CreateReviewRequest;
import com.looptask.review.dto.ReviewResponse;
import com.looptask.review.dto.StudentReviewsSummaryResponse;
import com.looptask.security.CustomUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Endpoints for submitting completed-project reviews and viewing student ratings.
 */
@RestController
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @PostMapping("/api/v1/projects/{projectId}/reviews")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<ReviewResponse>> submitReview(
            @PathVariable Long projectId,
            @Valid @RequestBody CreateReviewRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest servletRequest
    ) {
        ReviewResponse created = reviewService.submitReview(
                projectId, principal.getUserId(), request, servletRequest.getRemoteAddr()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Review submitted successfully.", created));
    }

    @GetMapping("/api/v1/projects/{projectId}/reviews")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<List<ReviewResponse>>> getProjectReviews(
            @PathVariable Long projectId,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Project reviews fetched.",
                reviewService.getProjectReviews(projectId, principal.getUserId())
        ));
    }

    @GetMapping("/api/v1/students/{userId}/reviews")
    public ResponseEntity<ApiResponse<StudentReviewsSummaryResponse>> getStudentReviews(
            @PathVariable Long userId,
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Student reviews fetched.",
                reviewService.getStudentReviews(userId, principal.getUserId(), page, size)
        ));
    }
}
