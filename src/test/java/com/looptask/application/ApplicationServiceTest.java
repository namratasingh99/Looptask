package com.looptask.application;

import com.looptask.application.dto.AcceptApplicationResponse;
import com.looptask.application.dto.ApplyTaskRequest;
import com.looptask.audit.AuditService;
import com.looptask.college.College;
import com.looptask.college.CollegeRepository;
import com.looptask.college.CollegeStatus;
import com.looptask.common.exception.BusinessException;
import com.looptask.notification.NotificationService;
import com.looptask.project.Project;
import com.looptask.project.ProjectRepository;
import com.looptask.project.ProjectStatus;
import com.looptask.student.CollegeVerificationGuard;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {

    @Mock
    private ApplicationRepository applicationRepository;

    @Mock
    private TaskRepository taskRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private StudentProfileRepository studentProfileRepository;

    @Mock
    private CollegeRepository collegeRepository;

    @Mock
    private AuditService auditService;

    @Mock
    private NotificationService notificationService;

    private ApplicationService applicationService;

    @BeforeEach
    void setUp() {
        applicationService = new ApplicationService(
                applicationRepository,
                taskRepository,
                projectRepository,
                studentProfileRepository,
                collegeRepository,
                new CollegeVerificationGuard(studentProfileRepository),
                auditService,
                notificationService
        );
    }

    private StudentProfile verifiedStudent(Long userId, Long collegeId, String name) {
        User u = new User("s" + userId + "@glbitm.ac.in", "hash", Role.STUDENT, collegeId);
        ReflectionTestUtils.setField(u, "id", userId);
        ReflectionTestUtils.setField(u, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(u, "emailVerified", true);
        StudentProfile p = new StudentProfile(u, name, "G.L. Bajaj");
        ReflectionTestUtils.setField(p, "userId", userId);
        p.markAutoVerifiedByOtp(Instant.now());
        return p;
    }

    @Test
    void studentCannotApplyToOwnTask() {
        StudentProfile creator = verifiedStudent(10L, 1L, "Creator");
        Task task = new Task(
                10L, 1L, "Task Title", "Long detailed task description here.",
                TaskCategory.DEVELOPMENT, TaskType.FIXED_PRICE,
                new BigDecimal("1500"), null, null, TaskVisibility.ALL_COLLEGES, null, Set.of()
        );
        ReflectionTestUtils.setField(task, "id", 50L);

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(taskRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(task));

        ApplyTaskRequest req = new ApplyTaskRequest(new BigDecimal("1400"), 5, "I can build this cleanly.", null);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> applicationService.applyToTask(50L, 10L, req));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("You cannot apply to your own task.", ex.getMessage());
        verify(applicationRepository, never()).save(any());
        verify(taskRepository, never()).save(any());
    }

    @Test
    void eligibleStudentCanApplyToAnotherStudentsTask() {
        StudentProfile applicant = verifiedStudent(20L, 1L, "Freelancer");
        Task task = new Task(
                10L, 1L, "Task Title", "Long detailed task description here.",
                TaskCategory.DEVELOPMENT, TaskType.FIXED_PRICE,
                new BigDecimal("1500"), null, null, TaskVisibility.ALL_COLLEGES, null, Set.of()
        );
        ReflectionTestUtils.setField(task, "id", 50L);
        College college = new College("G.L. Bajaj", "GLBITM", "glbitm.ac.in", "Greater Noida", "UP", CollegeStatus.ACTIVE);
        ReflectionTestUtils.setField(college, "id", 1L);

        when(studentProfileRepository.findWithUserByUserId(20L)).thenReturn(Optional.of(applicant));
        when(taskRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(task));
        when(applicationRepository.findByTaskIdAndApplicantUserId(50L, 20L)).thenReturn(Optional.empty());
        when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> {
            Application a = inv.getArgument(0);
            ReflectionTestUtils.setField(a, "id", 91L);
            return a;
        });
        when(collegeRepository.findById(1L)).thenReturn(Optional.of(college));

        ApplyTaskRequest req = new ApplyTaskRequest(new BigDecimal("1400"), 4, "I can deliver this cleanly.", "GitHub link");
        var response = applicationService.applyToTask(50L, 20L, req);

        assertEquals(91L, response.id());
        assertEquals(20L, response.applicantUserId());
        assertEquals(ApplicationStatus.PENDING, response.status());
        assertEquals(1, task.getApplicationCount());
    }

    @Test
    void duplicateApplicationThrowsConflict() {
        StudentProfile applicant = verifiedStudent(20L, 1L, "Freelancer");
        Task task = new Task(
                10L, 1L, "Task Title", "Long detailed task description here.",
                TaskCategory.DEVELOPMENT, TaskType.FIXED_PRICE,
                new BigDecimal("1500"), null, null, TaskVisibility.ALL_COLLEGES, null, Set.of()
        );
        ReflectionTestUtils.setField(task, "id", 50L);
        Application existing = new Application(50L, 20L, new BigDecimal("1400"), 4, "Existing application text.", null);

        when(studentProfileRepository.findWithUserByUserId(20L)).thenReturn(Optional.of(applicant));
        when(taskRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(task));
        when(applicationRepository.findByTaskIdAndApplicantUserId(50L, 20L)).thenReturn(Optional.of(existing));

        ApplyTaskRequest req = new ApplyTaskRequest(new BigDecimal("1400"), 4, "Trying duplicate application.", null);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> applicationService.applyToTask(50L, 20L, req));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    void acceptApplicationRejectsCompetingPendingAndCreatesSingleProject() {
        StudentProfile creator = verifiedStudent(10L, 1L, "Creator");
        StudentProfile freelancer = verifiedStudent(20L, 1L, "Freelancer");
        Task task = new Task(
                10L, 1L, "Build REST API", "Need Spring Boot REST API with tests.",
                TaskCategory.DEVELOPMENT, TaskType.FIXED_PRICE,
                new BigDecimal("3000"), null, null, TaskVisibility.ALL_COLLEGES, null, Set.of()
        );
        ReflectionTestUtils.setField(task, "id", 50L);

        Application winning = new Application(50L, 20L, new BigDecimal("2800"), 5, "Experienced with Spring.", null);
        ReflectionTestUtils.setField(winning, "id", 90L);

        College college = new College("G.L. Bajaj", "GLBITM", "glbitm.ac.in", "Greater Noida", "UP", CollegeStatus.ACTIVE);
        ReflectionTestUtils.setField(college, "id", 1L);

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(studentProfileRepository.findWithUserByUserId(20L)).thenReturn(Optional.of(freelancer));
        when(studentProfileRepository.findAllById(any())).thenReturn(List.of(creator, freelancer));
        when(applicationRepository.findById(90L)).thenReturn(Optional.of(winning));
        when(taskRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(task));
        when(projectRepository.existsByTaskId(50L)).thenReturn(false);
        when(applicationRepository.saveAndFlush(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));
        when(projectRepository.save(any(Project.class))).thenAnswer(inv -> {
            Project p = inv.getArgument(0);
            ReflectionTestUtils.setField(p, "id", 200L);
            return p;
        });
        when(collegeRepository.findById(1L)).thenReturn(Optional.of(college));

        AcceptApplicationResponse result = applicationService.acceptApplication(90L, 10L, "Welcome aboard", "127.0.0.1");

        assertEquals(ApplicationStatus.ACCEPTED, result.application().status());
        assertEquals(200L, result.project().id());
        assertEquals(ProjectStatus.IN_PROGRESS, result.project().status());
        assertEquals(TaskStatus.IN_PROGRESS, task.getStatus());
        verify(applicationRepository).rejectCompetingPendingApplications(eq(50L), eq(90L), any(), any());
    }

    @Test
    void acceptApplicationRejectsApplicantWhoWasRevokedAfterApplying() {
        StudentProfile creator = verifiedStudent(10L, 1L, "Creator");
        User revokedUser = new User("s20@glbitm.ac.in", "hash", Role.STUDENT, null);
        ReflectionTestUtils.setField(revokedUser, "id", 20L);
        ReflectionTestUtils.setField(revokedUser, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(revokedUser, "emailVerified", true);
        StudentProfile revokedProfile = new StudentProfile(revokedUser, "Revoked Freelancer", "GLBITM");
        ReflectionTestUtils.setField(revokedProfile, "userId", 20L);
        revokedProfile.revokeCollegeVerification(1L, 99L, "Revoked", Instant.now());

        Task task = new Task(
                10L, 1L, "Build REST API", "Need Spring Boot REST API with tests.",
                TaskCategory.DEVELOPMENT, TaskType.FIXED_PRICE,
                new BigDecimal("3000"), null, null, TaskVisibility.ALL_COLLEGES, null, Set.of()
        );
        ReflectionTestUtils.setField(task, "id", 50L);
        Application app = new Application(50L, 20L, new BigDecimal("2800"), 5, "Proposal.", null);
        ReflectionTestUtils.setField(app, "id", 90L);

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(studentProfileRepository.findWithUserByUserId(20L)).thenReturn(Optional.of(revokedProfile));
        when(applicationRepository.findById(90L)).thenReturn(Optional.of(app));
        when(taskRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(task));
        when(projectRepository.existsByTaskId(50L)).thenReturn(false);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> applicationService.acceptApplication(90L, 10L, null, "127.0.0.1"));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    void secondAcceptanceBlockedWhenTaskNoLongerOpen() {
        StudentProfile creator = verifiedStudent(10L, 1L, "Creator");
        Task task = new Task(
                10L, 1L, "Build REST API", "Need Spring Boot REST API with tests.",
                TaskCategory.DEVELOPMENT, TaskType.FIXED_PRICE,
                new BigDecimal("3000"), null, null, TaskVisibility.ALL_COLLEGES, null, Set.of()
        );
        ReflectionTestUtils.setField(task, "id", 50L);
        task.markInProgress();

        Application second = new Application(50L, 30L, new BigDecimal("2500"), 4, "Second applicant.", null);
        ReflectionTestUtils.setField(second, "id", 91L);

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(applicationRepository.findById(91L)).thenReturn(Optional.of(second));
        when(taskRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(task));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> applicationService.acceptApplication(91L, 10L, null, "127.0.0.1"));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }
}
