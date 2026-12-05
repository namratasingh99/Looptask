package com.looptask.review;

import com.looptask.common.PageResponse;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.config.SecurityConfig;
import com.looptask.review.dto.ReviewResponse;
import com.looptask.review.dto.StudentReviewsSummaryResponse;
import com.looptask.security.CustomUserDetails;
import com.looptask.security.InMemoryRateLimiter;
import com.looptask.security.RestAccessDeniedHandler;
import com.looptask.security.RestAuthenticationEntryPoint;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReviewController.class)
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        InMemoryRateLimiter.class
})
class ReviewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReviewService reviewService;

    private Authentication auth(Long userId, Role role) {
        User user = new User("u" + userId + "@glbitm.ac.in", "hash", role, 1L);
        ReflectionTestUtils.setField(user, "id", userId);
        ReflectionTestUtils.setField(user, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "emailVerified", true);
        CustomUserDetails details = new CustomUserDetails(user);
        return new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
    }

    @Test
    void privateStudentReviewsReturn404ToOtherUsers() throws Exception {
        when(reviewService.getStudentReviews(20L, 10L, 0, 10))
                .thenThrow(new ResourceNotFoundException("Student profile not found."));

        mockMvc.perform(get("/api/v1/students/20/reviews")
                        .with(authentication(auth(10L, Role.STUDENT))))
                .andExpect(status().isNotFound());
    }

    @Test
    void studentCanSubmitAndFetchPublicReviews() throws Exception {
        ReviewResponse created = new ReviewResponse(
                1L, 5L, "Campus App", 10L, "Aarav", 20L, "Priya", 5, "Excellent delivery!", Instant.now()
        );
        when(reviewService.submitReview(eq(5L), eq(10L), any(), any())).thenReturn(created);
        when(reviewService.getStudentReviews(20L, 10L, 0, 10)).thenReturn(
                new StudentReviewsSummaryResponse(5.0, 1, new PageResponse<>(List.of(created), 0, 10, 1, 1, false))
        );

        mockMvc.perform(post("/api/v1/projects/5/reviews")
                        .with(authentication(auth(10L, Role.STUDENT)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rating": 5,
                                  "comment": "Excellent delivery!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.rating").value(5));

        mockMvc.perform(get("/api/v1/students/20/reviews")
                        .with(authentication(auth(10L, Role.STUDENT))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.averageRating").value(5.0));
    }
}
