package com.looptask.review;

import com.looptask.audit.AuditAction;
import com.looptask.audit.AuditService;
import com.looptask.common.PageResponse;
import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.notification.NotificationService;
import com.looptask.notification.NotificationType;
import com.looptask.project.Project;
import com.looptask.project.ProjectRepository;
import com.looptask.project.ProjectStatus;
import com.looptask.review.dto.CreateReviewRequest;
import com.looptask.review.dto.ReviewResponse;
import com.looptask.review.dto.StudentReviewsSummaryResponse;
import com.looptask.student.CollegeVerificationGuard;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Manages completed-project reviews, duplicate prevention, and student average rating calculations.
 */
@Service
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final ProjectRepository projectRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final CollegeVerificationGuard collegeVerificationGuard;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public ReviewService(
            ReviewRepository reviewRepository,
            ProjectRepository projectRepository,
            StudentProfileRepository studentProfileRepository,
            CollegeVerificationGuard collegeVerificationGuard,
            NotificationService notificationService,
            AuditService auditService
    ) {
        this.reviewRepository = reviewRepository;
        this.projectRepository = projectRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.collegeVerificationGuard = collegeVerificationGuard;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    @Transactional
    public ReviewResponse submitReview(
            Long projectId,
            Long reviewerUserId,
            CreateReviewRequest request,
            String ipAddress
    ) {
        StudentProfile reviewer = collegeVerificationGuard.requireVerifiedStudent(reviewerUserId);
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.isParticipant(reviewerUserId)) {
            throw new BusinessException("Only project participants can submit a review.", HttpStatus.FORBIDDEN);
        }
        if (project.getStatus() != ProjectStatus.COMPLETED) {
            throw new BusinessException("Reviews can only be submitted after project completion.",
                    HttpStatus.CONFLICT);
        }
        if (reviewRepository.existsByProjectIdAndReviewerUserId(projectId, reviewerUserId)) {
            throw new BusinessException("You have already reviewed this project.", HttpStatus.CONFLICT);
        }

        Long revieweeUserId = project.getCreatorUserId().equals(reviewerUserId)
                ? project.getFreelancerUserId()
                : project.getCreatorUserId();

        Review saved = reviewRepository.save(new Review(
                projectId,
                reviewerUserId,
                revieweeUserId,
                request.rating(),
                request.comment().trim()
        ));

        auditService.record(
                reviewerUserId,
                Role.STUDENT.name(),
                AuditAction.REVIEW_SUBMITTED,
                "REVIEW",
                saved.getId(),
                project.getCollegeId(),
                ipAddress,
                Map.of("projectId", projectId, "revieweeUserId", revieweeUserId, "rating", request.rating())
        );

        notificationService.notify(
                revieweeUserId,
                NotificationType.REVIEW_RECEIVED,
                "You received a new review (" + request.rating() + "/5)",
                reviewer.getFullName() + " reviewed your collaboration on \"" + project.getTitle() + "\".",
                "/pages/student-profile.html?id=" + revieweeUserId
        );

        String revieweeName = studentProfileRepository.findById(revieweeUserId)
                .map(StudentProfile::getFullName)
                .orElse("Student");
        return ReviewResponse.from(saved, project.getTitle(), reviewer.getFullName(), revieweeName);
    }

    @Transactional(readOnly = true)
    public List<ReviewResponse> getProjectReviews(Long projectId, Long actorUserId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.isParticipant(actorUserId)) {
            throw new BusinessException("Only project participants can view project reviews.", HttpStatus.FORBIDDEN);
        }
        List<Review> reviews = reviewRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        Map<Long, String> names = resolveParticipantNames(List.of(project.getCreatorUserId(), project.getFreelancerUserId()));
        return reviews.stream()
                .map(r -> ReviewResponse.from(
                        r,
                        project.getTitle(),
                        names.getOrDefault(r.getReviewerUserId(), "Student"),
                        names.getOrDefault(r.getRevieweeUserId(), "Student")
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public StudentReviewsSummaryResponse getStudentReviews(Long targetUserId, Long viewerUserId, int page, int size) {
        StudentProfile target = studentProfileRepository.findWithUserByUserId(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        boolean isOwner = targetUserId.equals(viewerUserId);
        if (!isOwner && (!target.isPublic() || target.getUser().getAccountStatus() != AccountStatus.ACTIVE)) {
            throw new ResourceNotFoundException("Student profile not found.");
        }
        long count = reviewRepository.countByRevieweeUserId(targetUserId);
        Double rawAvg = reviewRepository.findAverageRatingByRevieweeUserId(targetUserId);
        double avg = rawAvg != null ? Math.round(rawAvg * 100.0) / 100.0 : 0.0;

        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50));
        Page<Review> reviewPage = reviewRepository.findByRevieweeUserIdOrderByCreatedAtDesc(targetUserId, pageable);

        Set<Long> reviewerIds = new HashSet<>();
        Set<Long> projectIds = new HashSet<>();
        for (Review r : reviewPage.getContent()) {
            reviewerIds.add(r.getReviewerUserId());
            projectIds.add(r.getProjectId());
        }
        Map<Long, String> reviewerNames = resolveParticipantNames(reviewerIds);
        Map<Long, String> projectTitles = projectIds.isEmpty()
                ? Map.of()
                : projectRepository.findAllById(projectIds).stream()
                        .collect(Collectors.toMap(Project::getId, Project::getTitle));

        Page<ReviewResponse> dtoPage = reviewPage.map(r -> ReviewResponse.from(
                r,
                projectTitles.getOrDefault(r.getProjectId(), "Completed Project"),
                reviewerNames.getOrDefault(r.getReviewerUserId(), "Student"),
                target.getFullName()
        ));

        return new StudentReviewsSummaryResponse(avg, count, PageResponse.from(dtoPage));
    }

    private Map<Long, String> resolveParticipantNames(Iterable<Long> userIds) {
        Map<Long, String> map = new HashMap<>();
        studentProfileRepository.findAllById(userIds).forEach(p -> map.put(p.getUserId(), p.getFullName()));
        return map;
    }
}
