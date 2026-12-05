package com.looptask.submission;

import com.looptask.audit.AuditService;
import com.looptask.common.exception.BusinessException;
import com.looptask.notification.NotificationService;
import com.looptask.project.Project;
import com.looptask.project.ProjectProgressHistory;
import com.looptask.project.ProjectProgressHistoryRepository;
import com.looptask.project.ProjectRepository;
import com.looptask.project.ProjectStatus;
import com.looptask.student.CollegeVerificationGuard;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.submission.dto.ApproveSubmissionRequest;
import com.looptask.submission.dto.CreateSubmissionRequest;
import com.looptask.submission.dto.SubmissionResponse;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubmissionServiceTest {

    @TempDir
    Path tempStorageDir;

    @Mock
    private SubmissionRepository submissionRepository;

    @Mock
    private SubmissionFileRepository submissionFileRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private ProjectProgressHistoryRepository progressHistoryRepository;

    @Mock
    private StudentProfileRepository studentProfileRepository;

    @Mock
    private NotificationService notificationService;

    @Mock
    private AuditService auditService;

    private SubmissionFileStorageService fileStorageService;
    private SubmissionService submissionService;

    @BeforeEach
    void setUp() {
        fileStorageService = new SubmissionFileStorageService(tempStorageDir.toString());
        submissionService = new SubmissionService(
                submissionRepository,
                submissionFileRepository,
                fileStorageService,
                projectRepository,
                progressHistoryRepository,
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
    void freelancerSubmitsEvidenceWithFilesWithoutAlteringOfficialProgressAndCreatorApprovesProgress() {
        StudentProfile creator = verified(10L, "Creator");
        StudentProfile freelancer = verified(20L, "Freelancer");

        Project project = new Project(
                50L, 90L, 10L, 20L, 1L, "Campus App", new BigDecimal("2500"), null, Instant.now()
        );
        ReflectionTestUtils.setField(project, "id", 5L);

        when(studentProfileRepository.findWithUserByUserId(20L)).thenReturn(Optional.of(freelancer));
        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(studentProfileRepository.findById(20L)).thenReturn(Optional.of(freelancer));
        when(projectRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(project));
        when(projectRepository.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));
        when(submissionRepository.save(any(Submission.class))).thenAnswer(inv -> {
            Submission s = inv.getArgument(0);
            if (s.getId() == null) {
                ReflectionTestUtils.setField(s, "id", (long) s.getVersionNumber() * 10L);
            }
            return s;
        });
        when(submissionFileRepository.save(any(SubmissionFile.class))).thenAnswer(inv -> {
            SubmissionFile sf = inv.getArgument(0);
            ReflectionTestUtils.setField(sf, "id", 101L);
            return sf;
        });

        MockMultipartFile pdfFile = new MockMultipartFile(
                "files", "progress-report.pdf", "application/pdf",
                "%PDF-1.4\nSample evidence".getBytes(StandardCharsets.UTF_8)
        );
        when(submissionRepository.findTopByProjectIdOrderByVersionNumberDesc(5L)).thenReturn(Optional.empty());

        SubmissionResponse v1 = submissionService.submitWork(
                5L, 20L,
                new CreateSubmissionRequest(
                        "Homepage and navbar completed",
                        "Built responsive header, hero, and mobile menu.",
                        "Header & hero", "Services & footer",
                        "https://github.com/repo", "https://demo.example.com", null
                ),
                List.of(pdfFile),
                "127.0.0.1"
        );
        assertEquals(1, v1.versionNumber());
        assertEquals("Homepage and navbar completed", v1.title());
        assertEquals(1, v1.files().size());
        assertEquals(0, project.getProgressPercentage());

        Submission v1Entity = new Submission(
                5L, 20L, 1, "Homepage and navbar completed",
                "Built responsive header, hero, and mobile menu.",
                "Header & hero", "Services & footer",
                "https://github.com/repo", "https://demo.example.com", null
        );
        ReflectionTestUtils.setField(v1Entity, "id", 10L);
        when(submissionRepository.findById(10L)).thenReturn(Optional.of(v1Entity));

        // Freelancer cannot approve their own submission
        BusinessException selfApprove = assertThrows(BusinessException.class, () -> submissionService.approveSubmission(
                10L, 20L, new ApproveSubmissionRequest(50, "Self approving"), "127.0.0.1"
        ));
        assertEquals(HttpStatus.FORBIDDEN, selfApprove.getStatus());
        assertEquals(0, project.getProgressPercentage());

        // Creator approves submission at 30% -> project updates to 30% and does NOT auto-complete
        when(submissionRepository.existsByProjectIdAndStatusAndIdNot(5L, SubmissionStatus.PENDING_REVIEW, 10L))
                .thenReturn(false);
        SubmissionResponse approved = submissionService.approveSubmission(
                10L, 10L, new ApproveSubmissionRequest(30, "Good navigation structure."), "127.0.0.1"
        );
        assertEquals(SubmissionStatus.APPROVED, approved.status());
        assertEquals(30, approved.approvedProgressPercentage());
        assertEquals(30, project.getProgressPercentage());
        assertEquals(ProjectStatus.IN_PROGRESS, project.getStatus());

        ArgumentCaptor<ProjectProgressHistory> histCaptor = ArgumentCaptor.forClass(ProjectProgressHistory.class);
        verify(progressHistoryRepository).save(histCaptor.capture());
        assertEquals(0, histCaptor.getValue().getPreviousPercentage());
        assertEquals(30, histCaptor.getValue().getNewPercentage());
        assertEquals(10L, histCaptor.getValue().getApprovedByUserId());

        // Duplicate approval rejected
        BusinessException dupApprove = assertThrows(BusinessException.class, () -> submissionService.approveSubmission(
                10L, 10L, new ApproveSubmissionRequest(60, "Again"), "127.0.0.1"
        ));
        assertEquals(HttpStatus.CONFLICT, dupApprove.getStatus());
    }

    @Test
    void creatorApprovingAt100PercentDoesNotAutoCompleteProject() {
        StudentProfile creator = verified(10L, "Creator");
        StudentProfile freelancer = verified(20L, "Freelancer");
        Project project = new Project(
                50L, 90L, 10L, 20L, 1L, "Campus App", new BigDecimal("2500"), null, Instant.now()
        );
        ReflectionTestUtils.setField(project, "id", 5L);
        Submission sub = new Submission(
                5L, 20L, 1, "All sections complete", "Finished full landing page.", null, null, null, null, null
        );
        ReflectionTestUtils.setField(sub, "id", 15L);

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(studentProfileRepository.findById(20L)).thenReturn(Optional.of(freelancer));
        when(submissionRepository.findById(15L)).thenReturn(Optional.of(sub));
        when(submissionRepository.save(any(Submission.class))).thenAnswer(inv -> inv.getArgument(0));
        when(projectRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(project));
        when(submissionRepository.existsByProjectIdAndStatusAndIdNot(5L, SubmissionStatus.PENDING_REVIEW, 15L))
                .thenReturn(false);

        SubmissionResponse approved = submissionService.approveSubmission(
                15L, 10L, new ApproveSubmissionRequest(100, "100% ready for final check"), "127.0.0.1"
        );
        assertEquals(100, approved.approvedProgressPercentage());
        assertEquals(100, project.getProgressPercentage());
        assertEquals(ProjectStatus.IN_PROGRESS, project.getStatus());
    }

    @Test
    void creatorRevisionAndRejectionLeaveOfficialProgressUnchangedAndPreserveSubmission() {
        StudentProfile creator = verified(10L, "Creator");
        StudentProfile freelancer = verified(20L, "Freelancer");
        Project project = new Project(
                50L, 90L, 10L, 20L, 1L, "Campus App", new BigDecimal("2500"), null, Instant.now()
        );
        ReflectionTestUtils.setField(project, "id", 5L);
        ReflectionTestUtils.setField(project, "progressPercentage", 40);

        Submission s1 = new Submission(5L, 20L, 1, "Services section", "Added services cards.", null, null, null, null, null);
        ReflectionTestUtils.setField(s1, "id", 11L);

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(studentProfileRepository.findById(20L)).thenReturn(Optional.of(freelancer));
        when(submissionRepository.findById(11L)).thenReturn(Optional.of(s1));
        when(projectRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(project));
        when(submissionRepository.save(any(Submission.class))).thenAnswer(inv -> inv.getArgument(0));

        SubmissionResponse rev = submissionService.requestRevision(11L, 10L, "Fix card alignment on mobile.");
        assertEquals(SubmissionStatus.REVISION_REQUESTED, rev.status());
        assertEquals(40, project.getProgressPercentage());

        Submission s2 = new Submission(5L, 20L, 2, "Footer draft", "Submitted wrong footer.", null, null, null, null, null);
        ReflectionTestUtils.setField(s2, "id", 12L);
        when(submissionRepository.findById(12L)).thenReturn(Optional.of(s2));
        when(submissionRepository.existsByProjectIdAndStatusAndIdNot(5L, SubmissionStatus.PENDING_REVIEW, 12L))
                .thenReturn(false);

        SubmissionResponse rej = submissionService.rejectSubmission(12L, 10L, "Does not match project scope.", "127.0.0.1");
        assertEquals(SubmissionStatus.REJECTED, rej.status());
        assertEquals(40, project.getProgressPercentage());
        assertEquals(ProjectStatus.IN_PROGRESS, project.getStatus());
    }

    @Test
    void uploadValidationRejectsUnsafeFilesExceedingLimitsAndBlocksOutsiderDownloads() {
        StudentProfile freelancer = verified(20L, "Freelancer");
        Project project = new Project(
                50L, 90L, 10L, 20L, 1L, "Campus App", new BigDecimal("2500"), null, Instant.now()
        );
        ReflectionTestUtils.setField(project, "id", 5L);

        when(studentProfileRepository.findWithUserByUserId(20L)).thenReturn(Optional.of(freelancer));
        when(projectRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(project));

        CreateSubmissionRequest req = new CreateSubmissionRequest(
                "Evidence batch", "Attaching project files for inspection.", null, null, null, null, null
        );

        MockMultipartFile htmlUpload = new MockMultipartFile(
                "files", "exploit.html", "text/html", "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8)
        );
        BusinessException badExt = assertThrows(BusinessException.class,
                () -> submissionService.submitWork(5L, 20L, req, List.of(htmlUpload), "127.0.0.1"));
        assertEquals(HttpStatus.BAD_REQUEST, badExt.getStatus());

        MockMultipartFile spoofedPng = new MockMultipartFile(
                "files", "fake.png", "image/png", "NOT_A_PNG_FILE".getBytes(StandardCharsets.UTF_8)
        );
        BusinessException badMagic = assertThrows(BusinessException.class,
                () -> submissionService.submitWork(5L, 20L, req, List.of(spoofedPng), "127.0.0.1"));
        assertEquals(HttpStatus.BAD_REQUEST, badMagic.getStatus());

        List<MultipartFile> sixTxt = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            sixTxt.add(new MockMultipartFile("files", "note" + i + ".txt", "text/plain", "ok".getBytes(StandardCharsets.UTF_8)));
        }
        BusinessException tooMany = assertThrows(BusinessException.class,
                () -> submissionService.submitWork(5L, 20L, req, sixTxt, "127.0.0.1"));
        assertEquals(HttpStatus.BAD_REQUEST, tooMany.getStatus());

        SubmissionFile sf = new SubmissionFile(10L, 5L, 20L, "report.txt", "proj_5/sub_10/abc.txt", "text/plain", 12L);
        ReflectionTestUtils.setField(sf, "id", 77L);
        when(submissionFileRepository.findById(77L)).thenReturn(Optional.of(sf));
        when(projectRepository.findById(5L)).thenReturn(Optional.of(project));

        BusinessException outsiderDl = assertThrows(BusinessException.class,
                () -> submissionService.loadAuthorizedFile(77L, 99L));
        assertEquals(HttpStatus.FORBIDDEN, outsiderDl.getStatus());
    }

    @Test
    void nonFreelancerBlockedFromSubmittingWork() {
        StudentProfile outsider = verified(99L, "Outsider");
        Project project = new Project(
                50L, 90L, 10L, 20L, 1L, "Campus App", new BigDecimal("2500"), null, Instant.now()
        );
        ReflectionTestUtils.setField(project, "id", 5L);

        when(studentProfileRepository.findWithUserByUserId(99L)).thenReturn(Optional.of(outsider));
        when(projectRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(project));

        BusinessException ex = assertThrows(BusinessException.class, () -> submissionService.submitWork(
                5L, 99L, new CreateSubmissionRequest("Trying to hijack delivery.", null, null), "127.0.0.1"
        ));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertNotNull(ex.getMessage());
    }
}
