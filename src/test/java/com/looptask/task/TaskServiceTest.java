package com.looptask.task;

import com.looptask.audit.AuditService;
import com.looptask.college.College;
import com.looptask.college.CollegeRepository;
import com.looptask.college.CollegeStatus;
import com.looptask.common.exception.BusinessException;
import com.looptask.security.CustomUserDetails;
import com.looptask.skill.SkillRepository;
import com.looptask.student.CollegeVerificationGuard;
import com.looptask.student.CollegeVerificationStatus;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.task.dto.CreateTaskRequest;
import com.looptask.task.dto.FeaturedTaskResponse;
import com.looptask.task.dto.TaskResponse;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock
    private TaskRepository taskRepository;

    @Mock
    private SkillRepository skillRepository;

    @Mock
    private StudentProfileRepository studentProfileRepository;

    @Mock
    private CollegeRepository collegeRepository;

    @Mock
    private AuditService auditService;

    private TaskService taskService;

    @BeforeEach
    void setUp() {
        CollegeVerificationGuard guard = new CollegeVerificationGuard(studentProfileRepository);
        taskService = new TaskService(
                taskRepository, skillRepository, studentProfileRepository,
                collegeRepository, guard, auditService
        );
    }

    @Test
    void unverifiedStudentCannotCreateTask() {
        User student = new User("pending@gmail.com", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(student, "id", 10L);
        ReflectionTestUtils.setField(student, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(student, "emailVerified", true);
        StudentProfile profile = new StudentProfile(student, "Pending Student", "GLBITM");
        ReflectionTestUtils.setField(profile, "userId", 10L);

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(profile));

        CreateTaskRequest request = new CreateTaskRequest(
                "Build Landing Page",
                "Need a responsive HTML and CSS landing page for campus fest.",
                TaskCategory.DESIGN, TaskType.FIXED_PRICE,
                new BigDecimal("1500.00"), new BigDecimal("2500.00"),
                Instant.now().plus(7, ChronoUnit.DAYS),
                TaskVisibility.ALL_COLLEGES, null, List.of()
        );

        BusinessException ex = assertThrows(BusinessException.class,
                () -> taskService.createTask(10L, request, "127.0.0.1"));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    @Test
    void verifiedStudentCreatesTaskWithInheritedCollege() {
        User student = new User("verified@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(student, "id", 10L);
        ReflectionTestUtils.setField(student, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(student, "emailVerified", true);
        StudentProfile profile = new StudentProfile(student, "Aarav Sharma", "GLBITM");
        ReflectionTestUtils.setField(profile, "userId", 10L);
        profile.markAutoVerifiedByOtp(Instant.now());

        College college = new College("G.L. Bajaj", "GLBITM", "glbitm.ac.in", "Greater Noida", "UP", CollegeStatus.ACTIVE);
        ReflectionTestUtils.setField(college, "id", 1L);

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(profile));
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> {
            Task t = inv.getArgument(0);
            ReflectionTestUtils.setField(t, "id", 77L);
            return t;
        });
        when(collegeRepository.findById(1L)).thenReturn(Optional.of(college));

        CreateTaskRequest request = new CreateTaskRequest(
                "Campus Event Microsite",
                "Develop a responsive event portal with schedule and registration details.",
                TaskCategory.DEVELOPMENT, TaskType.FIXED_PRICE,
                new BigDecimal("3000.00"), new BigDecimal("5000.00"),
                Instant.now().plus(10, ChronoUnit.DAYS),
                TaskVisibility.MY_COLLEGE, null, List.of()
        );

        TaskResponse response = taskService.createTask(10L, request, "127.0.0.1");
        assertEquals(77L, response.id());
        assertEquals(1L, response.collegeId());
        assertEquals(TaskVisibility.MY_COLLEGE, response.visibility());
        assertEquals(TaskStatus.OPEN, response.status());
    }

    @Test
    void myCollegeTaskBlocksStudentsFromDifferentCollege() {
        Task privateCollegeTask = new Task(
                10L, 1L, "Campus Only Task", "Internal campus design work description text.",
                TaskCategory.DESIGN, TaskType.FIXED_PRICE,
                new BigDecimal("1000.00"), null, null, TaskVisibility.MY_COLLEGE, null, Set.of()
        );
        ReflectionTestUtils.setField(privateCollegeTask, "id", 55L);

        User otherCollegeStudent = new User("other@other.ac.in", "hash", Role.STUDENT, 2L);
        ReflectionTestUtils.setField(otherCollegeStudent, "id", 20L);
        ReflectionTestUtils.setField(otherCollegeStudent, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(otherCollegeStudent, "emailVerified", true);
        StudentProfile otherProfile = new StudentProfile(otherCollegeStudent, "Other Student", "Other College");
        ReflectionTestUtils.setField(otherProfile, "userId", 20L);
        otherProfile.markAutoVerifiedByOtp(Instant.now());

        when(taskRepository.findWithSkillsById(55L)).thenReturn(Optional.of(privateCollegeTask));
        when(studentProfileRepository.findWithUserByUserId(20L)).thenReturn(Optional.of(otherProfile));

        CustomUserDetails viewer = new CustomUserDetails(otherCollegeStudent);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> taskService.getTask(55L, viewer));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    @Test
    void staleSessionCollegeIdStillResolvesLiveVerifiedCollege() {
        Task collegeTask = new Task(
                10L, 1L, "Campus Only Task", "Internal campus design work description text.",
                TaskCategory.DESIGN, TaskType.FIXED_PRICE,
                new BigDecimal("1000.00"), null, null, TaskVisibility.MY_COLLEGE, null, Set.of()
        );
        ReflectionTestUtils.setField(collegeTask, "id", 55L);

        // Session principal cached before OTP verification (collegeId == null)
        User staleSessionUser = new User("reverified@glbitm.ac.in", "hash", Role.STUDENT, null);
        ReflectionTestUtils.setField(staleSessionUser, "id", 25L);
        ReflectionTestUtils.setField(staleSessionUser, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(staleSessionUser, "emailVerified", true);
        CustomUserDetails stalePrincipal = new CustomUserDetails(staleSessionUser);

        // Live database state now has collegeId = 1L and VERIFIED
        User freshDbUser = new User("reverified@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(freshDbUser, "id", 25L);
        ReflectionTestUtils.setField(freshDbUser, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(freshDbUser, "emailVerified", true);
        StudentProfile freshProfile = new StudentProfile(freshDbUser, "Fresh Verified", "GLBITM");
        ReflectionTestUtils.setField(freshProfile, "userId", 25L);
        freshProfile.markAutoVerifiedByOtp(Instant.now());

        when(taskRepository.findWithSkillsById(55L)).thenReturn(Optional.of(collegeTask));
        when(studentProfileRepository.findWithUserByUserId(25L)).thenReturn(Optional.of(freshProfile));

        TaskResponse resp = taskService.getTask(55L, stalePrincipal);
        assertEquals(55L, resp.id());
    }

    @Test
    void listFeaturedPublicTasksReturnsAnonymizedOpenAllCollegesTasks() {
        Task publicTask = new Task(
                10L, 1L, "Campus Microsite", "Build a landing page for the robotics club.",
                TaskCategory.DEVELOPMENT, TaskType.FIXED_PRICE,
                new BigDecimal("2000.00"), new BigDecimal("3500.00"),
                Instant.now().plus(5, ChronoUnit.DAYS),
                TaskVisibility.ALL_COLLEGES, null, Set.of()
        );
        ReflectionTestUtils.setField(publicTask, "id", 88L);
        College college = new College("G.L. Bajaj", "GLBITM", "glbitm.ac.in", "Greater Noida", "UP", CollegeStatus.ACTIVE);
        ReflectionTestUtils.setField(college, "id", 1L);

        when(taskRepository.findByStatusAndVisibilityOrderByCreatedAtDesc(
                TaskStatus.OPEN, TaskVisibility.ALL_COLLEGES, PageRequest.of(0, 4)))
                .thenReturn(new PageImpl<>(List.of(publicTask)));
        when(taskRepository.findWithSkillsByIdIn(List.of(88L))).thenReturn(List.of(publicTask));
        when(collegeRepository.findAllById(Set.of(1L))).thenReturn(List.of(college));

        List<FeaturedTaskResponse> featured = taskService.listFeaturedPublicTasks();
        assertEquals(1, featured.size());
        assertEquals(88L, featured.getFirst().id());
        assertEquals("G.L. Bajaj", featured.getFirst().collegeName());
        assertEquals("Campus Microsite", featured.getFirst().title());
    }
}
