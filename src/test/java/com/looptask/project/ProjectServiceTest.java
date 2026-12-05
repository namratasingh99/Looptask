package com.looptask.project;

import com.looptask.audit.AuditService;
import com.looptask.college.CollegeRepository;
import com.looptask.common.exception.BusinessException;
import com.looptask.notification.NotificationService;
import com.looptask.notification.NotificationType;
import com.looptask.payment.PaymentRecordRepository;
import com.looptask.payment.PaymentStatus;
import com.looptask.project.dto.CancelProjectRequest;
import com.looptask.project.dto.CompleteProjectRequest;
import com.looptask.project.dto.ProjectResponse;
import com.looptask.project.dto.UpdateProjectProgressRequest;
import com.looptask.student.CollegeVerificationGuard;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.submission.Submission;
import com.looptask.submission.SubmissionRepository;
import com.looptask.submission.SubmissionStatus;
import com.looptask.task.Task;
import com.looptask.task.TaskCategory;
import com.looptask.task.TaskRepository;
import com.looptask.task.TaskStatus;
import com.looptask.task.TaskType;
import com.looptask.task.TaskVisibility;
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
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private TaskRepository taskRepository;

    @Mock
    private StudentProfileRepository studentProfileRepository;

    @Mock
    private CollegeRepository collegeRepository;

    @Mock
    private PaymentRecordRepository paymentRecordRepository;

    @Mock
    private SubmissionRepository submissionRepository;

    @Mock
    private ProjectProgressHistoryRepository progressHistoryRepository;

    @Mock
    private AuditService auditService;

    @Mock
    private NotificationService notificationService;

    private ProjectService projectService;

    @BeforeEach
    void setUp() {
        projectService = new ProjectService(
                projectRepository,
                taskRepository,
                studentProfileRepository,
                collegeRepository,
                paymentRecordRepository,
                submissionRepository,
                progressHistoryRepository,
                new CollegeVerificationGuard(studentProfileRepository),
                auditService,
                notificationService
        );
    }

    private StudentProfile verified(Long userId, String name) {
        User u = new User("s" + userId + "@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(u, "id", userId);
        ReflectionTestUtils.setField(u, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(u, "emailVerified", true);
        StudentProfile p = new StudentProfile(u, name, "GLBITM");
        ReflectionTestUtils.setField(p, "userId", userId);
        p.markAutoVerifiedByOtp(Instant.now());
        return p;
    }

    @Test
    void outsiderStudentBlockedFromViewingProject() {
        Project project = new Project(
                1L, 2L, 10L, 20L, 1L, "Campus App", new BigDecimal("2000"), null, Instant.now()
        );
        ReflectionTestUtils.setField(project, "id", 5L);
        when(projectRepository.findById(5L)).thenReturn(Optional.of(project));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> projectService.getProject(5L, 99L));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    @Test
    void freelancerBlockedFromDirectProgressUpdateWhileCreatorCanCancel() {
        StudentProfile creator = verified(10L, "Creator");
        StudentProfile freelancer = verified(20L, "Freelancer");
        Project project = new Project(
                1L, 2L, 10L, 20L, 1L, "Campus App", new BigDecimal("2000"), null, Instant.now()
        );
        ReflectionTestUtils.setField(project, "id", 5L);
        Task task = new Task(
                10L, 1L, "Campus App", "Detailed task description here.",
                TaskCategory.DEVELOPMENT, TaskType.FIXED_PRICE,
                new BigDecimal("2000"), null, null, TaskVisibility.ALL_COLLEGES, null, Set.of()
        );
        ReflectionTestUtils.setField(task, "id", 1L);
        task.markInProgress();

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(studentProfileRepository.findAllById(any())).thenReturn(List.of(creator, freelancer));
        when(projectRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(project));
        when(projectRepository.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));
        when(taskRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(task));
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

        BusinessException blocked = assertThrows(BusinessException.class,
                () -> projectService.updateProgress(5L, 20L, new UpdateProjectProgressRequest(80, "Direct override")));
        assertEquals(HttpStatus.FORBIDDEN, blocked.getStatus());
        assertEquals(0, project.getProgressPercentage());

        ProjectResponse cancelled = projectService.cancelProject(5L, 10L, new CancelProjectRequest("Scope changed"), "127.0.0.1");
        assertEquals(ProjectStatus.CANCELLED, cancelled.status());
        assertEquals(TaskStatus.CANCELLED, task.getStatus());
        assertEquals(PaymentStatus.UNPAID, cancelled.paymentStatus());
        org.mockito.Mockito.verify(notificationService).notify(
                org.mockito.ArgumentMatchers.eq(20L),
                org.mockito.ArgumentMatchers.eq(NotificationType.PROJECT_CANCELLED),
                any(), any(), any()
        );
    }

    @Test
    void onlyCreatorCanCompleteProjectWithApprovedSubmissionAndRecordsHistory() {
        StudentProfile creator = verified(10L, "Creator");
        StudentProfile freelancer = verified(20L, "Freelancer");
        Project project = new Project(
                1L, 2L, 10L, 20L, 1L, "Campus App", new BigDecimal("2000"), null, Instant.now()
        );
        ReflectionTestUtils.setField(project, "id", 5L);
        Task task = new Task(
                10L, 1L, "Campus App", "Detailed task description here.",
                TaskCategory.DEVELOPMENT, TaskType.FIXED_PRICE,
                new BigDecimal("2000"), null, null, TaskVisibility.ALL_COLLEGES, null, Set.of()
        );
        ReflectionTestUtils.setField(task, "id", 1L);
        task.markInProgress();

        Submission approvedSub = new Submission(
                5L, 20L, 1, "Final deliverable", "Full landing page complete.", null, null, null, null, null
        );
        ReflectionTestUtils.setField(approvedSub, "id", 30L);
        approvedSub.approve(10L, 80, "Looks great", Instant.now());

        when(studentProfileRepository.findWithUserByUserId(20L)).thenReturn(Optional.of(freelancer));
        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(projectRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(project));

        BusinessException freelancerAttempt = assertThrows(BusinessException.class,
                () -> projectService.completeProject(5L, 20L, new CompleteProjectRequest(30L, "Done"), "127.0.0.1"));
        assertEquals(HttpStatus.FORBIDDEN, freelancerAttempt.getStatus());

        when(submissionRepository.findById(30L)).thenReturn(Optional.of(approvedSub));
        when(projectRepository.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));
        when(taskRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(task));
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));
        when(studentProfileRepository.findAllById(any())).thenReturn(List.of(creator, freelancer));

        ProjectResponse completed = projectService.completeProject(
                5L, 10L, new CompleteProjectRequest(30L, "Approved final delivery"), "127.0.0.1"
        );
        assertEquals(ProjectStatus.COMPLETED, completed.status());
        assertEquals(100, completed.progressPercentage());
        assertEquals(TaskStatus.COMPLETED, task.getStatus());
        assertEquals(PaymentStatus.UNPAID, completed.paymentStatus());
        org.mockito.Mockito.verify(progressHistoryRepository).save(any(ProjectProgressHistory.class));
    }
}
