package com.looptask.dashboard;

import com.looptask.application.ApplicationRepository;
import com.looptask.application.ApplicationStatus;
import com.looptask.college.College;
import com.looptask.college.CollegeRepository;
import com.looptask.college.CollegeStatus;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.dashboard.dto.CollegeAdminOverviewResponse;
import com.looptask.dashboard.dto.StudentDashboardResponse;
import com.looptask.dashboard.dto.SuperAdminOverviewResponse;
import com.looptask.messaging.MessagingService;
import com.looptask.notification.NotificationService;
import com.looptask.project.ProjectRepository;
import com.looptask.project.ProjectService;
import com.looptask.project.ProjectStatus;
import com.looptask.project.dto.ProjectResponse;
import com.looptask.review.ReviewRepository;
import com.looptask.security.CustomUserDetails;
import com.looptask.student.CollegeVerificationStatus;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.task.TaskRepository;
import com.looptask.task.TaskService;
import com.looptask.task.TaskStatus;
import com.looptask.task.dto.TaskResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Aggregates live database counts and recent items for Student, College Admin, and Super Admin dashboards.
 */
@Service
public class DashboardService {

    private final StudentProfileRepository studentProfileRepository;
    private final CollegeRepository collegeRepository;
    private final TaskRepository taskRepository;
    private final ApplicationRepository applicationRepository;
    private final ProjectRepository projectRepository;
    private final ReviewRepository reviewRepository;
    private final NotificationService notificationService;
    private final MessagingService messagingService;
    private final TaskService taskService;
    private final ProjectService projectService;

    public DashboardService(
            StudentProfileRepository studentProfileRepository,
            CollegeRepository collegeRepository,
            TaskRepository taskRepository,
            ApplicationRepository applicationRepository,
            ProjectRepository projectRepository,
            ReviewRepository reviewRepository,
            NotificationService notificationService,
            MessagingService messagingService,
            TaskService taskService,
            ProjectService projectService
    ) {
        this.studentProfileRepository = studentProfileRepository;
        this.collegeRepository = collegeRepository;
        this.taskRepository = taskRepository;
        this.applicationRepository = applicationRepository;
        this.projectRepository = projectRepository;
        this.reviewRepository = reviewRepository;
        this.notificationService = notificationService;
        this.messagingService = messagingService;
        this.taskService = taskService;
        this.projectService = projectService;
    }

    @Transactional(readOnly = true)
    public StudentDashboardResponse getStudentDashboard(CustomUserDetails principal) {
        Long userId = principal.getUserId();
        StudentProfile profile = studentProfileRepository.findWithUserByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        Long collegeId = profile.getUser().getCollegeId();
        String collegeName = collegeId != null
                ? collegeRepository.findById(collegeId).map(College::getName).orElse(profile.getRequestedCollegeName())
                : profile.getRequestedCollegeName();

        Double rawAvg = reviewRepository.findAverageRatingByRevieweeUserId(userId);
        double avgRating = rawAvg != null ? Math.round(rawAvg * 100.0) / 100.0 : 0.0;
        long reviewCount = reviewRepository.countByRevieweeUserId(userId);

        List<TaskResponse> recentTasks = taskService.browseTasks(
                principal, null, null, null, null, null, null, TaskStatus.OPEN,
                null, null, "newest", 0, 5
        ).items();

        List<ProjectResponse> recentProjects = projectService.listMyProjects(
                userId, "all", null, 0, 5
        ).items();

        return new StudentDashboardResponse(
                userId,
                profile.getFullName(),
                collegeId,
                collegeName,
                profile.getCollegeVerificationStatus(),
                profile.getCompletionPercentage(),
                taskRepository.countByCreatorUserId(userId),
                taskRepository.countByCreatorUserIdAndStatus(userId, TaskStatus.OPEN),
                applicationRepository.countByApplicantUserIdAndStatus(userId, ApplicationStatus.PENDING),
                applicationRepository.countByApplicantUserIdAndStatus(userId, ApplicationStatus.ACCEPTED),
                projectRepository.countActiveForUser(userId),
                projectRepository.countCompletedForUser(userId),
                notificationService.getUnreadCount(userId),
                messagingService.getUnreadMessagesCount(userId),
                avgRating,
                reviewCount,
                recentTasks,
                recentProjects
        );
    }

    @Transactional(readOnly = true)
    public CollegeAdminOverviewResponse getCollegeAdminOverview(Long collegeId) {
        String collegeName = collegeRepository.findById(collegeId)
                .map(College::getName)
                .orElse("College");
        long totalProjects = projectRepository.countByCollegeId(collegeId);
        long completedProjects = projectRepository.countByCollegeIdAndStatus(collegeId, ProjectStatus.COMPLETED);
        return new CollegeAdminOverviewResponse(
                collegeId,
                collegeName,
                studentProfileRepository.countByUserCollegeId(collegeId),
                studentProfileRepository.countByUserCollegeIdAndCollegeVerificationStatus(
                        collegeId, CollegeVerificationStatus.VERIFIED),
                studentProfileRepository.countByUserCollegeIdAndCollegeVerificationStatus(
                        collegeId, CollegeVerificationStatus.PENDING),
                studentProfileRepository.countByUserCollegeIdAndCollegeVerificationStatus(
                        collegeId, CollegeVerificationStatus.REJECTED),
                studentProfileRepository.countRevokedStudentsByCollegeId(collegeId),
                taskRepository.countByCollegeId(collegeId),
                taskRepository.countByCollegeIdAndStatus(collegeId, TaskStatus.OPEN),
                totalProjects,
                completedProjects
        );
    }

    @Transactional(readOnly = true)
    public SuperAdminOverviewResponse getSuperAdminOverview() {
        return new SuperAdminOverviewResponse(
                collegeRepository.count(),
                collegeRepository.countByStatus(CollegeStatus.ACTIVE),
                collegeRepository.countByStatus(CollegeStatus.PENDING),
                studentProfileRepository.count(),
                studentProfileRepository.countByCollegeVerificationStatus(CollegeVerificationStatus.VERIFIED),
                studentProfileRepository.countByCollegeVerificationStatus(CollegeVerificationStatus.PENDING),
                taskRepository.count(),
                taskRepository.countByStatus(TaskStatus.OPEN),
                projectRepository.count(),
                projectRepository.countByStatus(ProjectStatus.COMPLETED),
                reviewRepository.count()
        );
    }
}
