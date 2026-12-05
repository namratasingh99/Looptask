package com.looptask.review;

import com.looptask.audit.AuditService;
import com.looptask.common.exception.BusinessException;
import com.looptask.notification.NotificationService;
import com.looptask.project.Project;
import com.looptask.project.ProjectRepository;
import com.looptask.review.dto.CreateReviewRequest;
import com.looptask.review.dto.ReviewResponse;
import com.looptask.student.CollegeVerificationGuard;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    @Mock
    private ReviewRepository reviewRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private StudentProfileRepository studentProfileRepository;

    @Mock
    private NotificationService notificationService;

    @Mock
    private AuditService auditService;

    private ReviewService reviewService;

    @BeforeEach
    void setUp() {
        reviewService = new ReviewService(
                reviewRepository,
                projectRepository,
                studentProfileRepository,
                new CollegeVerificationGuard(studentProfileRepository),
                notificationService,
                auditService
        );
    }

    private StudentProfile verified(Long userId, String name) {
        User u = new User("u" + userId + "@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(u, "id", userId);
        ReflectionTestUtils.setField(u, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(u, "emailVerified", true);
        StudentProfile p = new StudentProfile(u, name, "GLBITM");
        ReflectionTestUtils.setField(p, "userId", userId);
        p.markAutoVerifiedByOtp(Instant.now());
        return p;
    }

    @Test
    void cannotReviewIncompleteProject() {
        StudentProfile creator = verified(10L, "Creator");
        Project project = new Project(1L, 2L, 10L, 20L, 1L, "Portfolio Site", new BigDecimal("1800"), null, Instant.now());
        ReflectionTestUtils.setField(project, "id", 5L);

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(projectRepository.findById(5L)).thenReturn(Optional.of(project));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> reviewService.submitReview(5L, 10L, new CreateReviewRequest(5, "Great work!"), "127.0.0.1"));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    void completedProjectAllowsOneReviewPerParticipantAndBlocksDuplicate() {
        StudentProfile creator = verified(10L, "Creator");
        StudentProfile freelancer = verified(20L, "Freelancer");
        Project project = new Project(1L, 2L, 10L, 20L, 1L, "Portfolio Site", new BigDecimal("1800"), null, Instant.now());
        ReflectionTestUtils.setField(project, "id", 5L);
        project.markSubmitted();
        project.markCompleted(Instant.now());

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(studentProfileRepository.findById(20L)).thenReturn(Optional.of(freelancer));
        when(projectRepository.findById(5L)).thenReturn(Optional.of(project));
        when(reviewRepository.existsByProjectIdAndReviewerUserId(5L, 10L)).thenReturn(false).thenReturn(true);
        when(reviewRepository.save(any(Review.class))).thenAnswer(inv -> {
            Review r = inv.getArgument(0);
            ReflectionTestUtils.setField(r, "id", 44L);
            return r;
        });

        ReviewResponse created = reviewService.submitReview(
                5L, 10L, new CreateReviewRequest(5, "Delivered cleanly before deadline."), "127.0.0.1"
        );
        assertEquals(20L, created.revieweeUserId());
        assertEquals(5, created.rating());

        BusinessException dup = assertThrows(BusinessException.class,
                () -> reviewService.submitReview(5L, 10L, new CreateReviewRequest(5, "Trying again"), "127.0.0.1"));
        assertEquals(HttpStatus.CONFLICT, dup.getStatus());
    }

    @Test
    void privateProfileHidesStudentReviewsFromOtherViewers() {
        StudentProfile target = verified(20L, "Private Student");
        target.updateProfileDetails(
                "Private Student", null, null, null, null, null,
                null, null, null, null, null, null, false
        );
        when(studentProfileRepository.findWithUserByUserId(20L)).thenReturn(Optional.of(target));

        assertThrows(com.looptask.common.exception.ResourceNotFoundException.class,
                () -> reviewService.getStudentReviews(20L, 99L, 0, 10));
    }
}
