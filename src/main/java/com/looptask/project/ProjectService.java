package com.looptask.project;

import com.looptask.audit.AuditAction;
import com.looptask.audit.AuditService;
import com.looptask.college.College;
import com.looptask.college.CollegeRepository;
import com.looptask.common.PageResponse;
import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.notification.NotificationService;
import com.looptask.notification.NotificationType;
import com.looptask.payment.PaymentRecord;
import com.looptask.payment.PaymentRecordRepository;
import com.looptask.payment.PaymentStatus;
import com.looptask.project.dto.CancelProjectRequest;
import com.looptask.project.dto.CompleteProjectRequest;
import com.looptask.project.dto.ProjectProgressHistoryResponse;
import com.looptask.project.dto.ProjectResponse;
import com.looptask.project.dto.UpdateProjectProgressRequest;
import com.looptask.student.CollegeVerificationGuard;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.submission.Submission;
import com.looptask.submission.SubmissionRepository;
import com.looptask.submission.SubmissionStatus;
import com.looptask.task.Task;
import com.looptask.task.TaskRepository;
import com.looptask.user.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Manages active and historical freelance projects with strict participant-only access control.
 */
@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final CollegeRepository collegeRepository;
    private final PaymentRecordRepository paymentRecordRepository;
    private final SubmissionRepository submissionRepository;
    private final ProjectProgressHistoryRepository progressHistoryRepository;
    private final CollegeVerificationGuard collegeVerificationGuard;
    private final AuditService auditService;
    private final NotificationService notificationService;

    public ProjectService(
            ProjectRepository projectRepository,
            TaskRepository taskRepository,
            StudentProfileRepository studentProfileRepository,
            CollegeRepository collegeRepository,
            PaymentRecordRepository paymentRecordRepository,
            SubmissionRepository submissionRepository,
            ProjectProgressHistoryRepository progressHistoryRepository,
            CollegeVerificationGuard collegeVerificationGuard,
            AuditService auditService,
            NotificationService notificationService
    ) {
        this.projectRepository = projectRepository;
        this.taskRepository = taskRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.collegeRepository = collegeRepository;
        this.paymentRecordRepository = paymentRecordRepository;
        this.submissionRepository = submissionRepository;
        this.progressHistoryRepository = progressHistoryRepository;
        this.collegeVerificationGuard = collegeVerificationGuard;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProjectResponse> listMyProjects(
            Long studentUserId,
            String roleFilter,
            ProjectStatus status,
            int page,
            int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50));
        Page<Project> projectPage;
        if ("creator".equalsIgnoreCase(roleFilter)) {
            projectPage = projectRepository.findByCreator(studentUserId, status, pageable);
        } else if ("freelancer".equalsIgnoreCase(roleFilter)) {
            projectPage = projectRepository.findByFreelancer(studentUserId, status, pageable);
        } else {
            projectPage = projectRepository.findForParticipant(studentUserId, status, pageable);
        }
        return PageResponse.from(mapPageToResponses(projectPage));
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProject(Long projectId, Long actorUserId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        assertParticipant(project, actorUserId);
        return toResponse(project);
    }

    /**
     * Direct percentage updates by any user are disabled; progress changes only via creator submission approval.
     */
    public ProjectResponse updateProgress(Long projectId, Long actorUserId, UpdateProjectProgressRequest request) {
        throw new BusinessException(
                "Official project progress cannot be edited directly. Submit work evidence for task creator approval.",
                HttpStatus.FORBIDDEN
        );
    }

    @Transactional(readOnly = true)
    public List<ProjectProgressHistoryResponse> getProgressHistory(Long projectId, Long actorUserId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        assertParticipant(project, actorUserId);

        List<ProjectProgressHistory> entries = progressHistoryRepository.findByProjectIdOrderByApprovedAtDesc(projectId);
        if (entries.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = new HashSet<>();
        Set<Long> submissionIds = new HashSet<>();
        for (ProjectProgressHistory entry : entries) {
            userIds.add(entry.getApprovedByUserId());
            if (entry.getSubmissionId() != null) {
                submissionIds.add(entry.getSubmissionId());
            }
        }
        Map<Long, String> names = new HashMap<>();
        studentProfileRepository.findAllById(userIds).forEach(p -> names.put(p.getUserId(), p.getFullName()));
        Map<Long, String> submissionTitles = new HashMap<>();
        if (!submissionIds.isEmpty()) {
            submissionRepository.findAllById(submissionIds)
                    .forEach(s -> submissionTitles.put(s.getId(), s.getTitle()));
        }

        return entries.stream()
                .map(entry -> ProjectProgressHistoryResponse.from(
                        entry,
                        entry.getSubmissionId() != null
                                ? submissionTitles.getOrDefault(entry.getSubmissionId(), "Submission #" + entry.getSubmissionId())
                                : "Final Completion",
                        names.getOrDefault(entry.getApprovedByUserId(), "Task Creator")
                ))
                .toList();
    }

    @Transactional
    public ProjectResponse completeProject(
            Long projectId,
            Long actorUserId,
            CompleteProjectRequest request,
            String ipAddress
    ) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Project project = projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.getCreatorUserId().equals(actorUserId)) {
            throw new BusinessException("Only the task creator can approve final completion of this project.",
                    HttpStatus.FORBIDDEN);
        }

        Instant now = Instant.now();
        String feedback = request != null && StringUtils.hasText(request.feedback())
                ? request.feedback().trim()
                : null;
        Long finalSubmissionId = project.getLastApprovedSubmissionId();

        if (request != null && request.submissionId() != null) {
            Submission target = submissionRepository.findById(request.submissionId())
                    .orElseThrow(() -> new ResourceNotFoundException("Submission not found."));
            if (!target.getProjectId().equals(projectId)) {
                throw new BusinessException("Submission does not belong to this project.", HttpStatus.BAD_REQUEST);
            }
            if (target.getStatus() == SubmissionStatus.PENDING_REVIEW) {
                target.approve(actorUserId, 100, feedback, now);
                submissionRepository.save(target);
            } else if (target.getStatus() != SubmissionStatus.APPROVED) {
                throw new BusinessException("Only a pending or approved submission can be used for final completion.",
                        HttpStatus.CONFLICT);
            }
            finalSubmissionId = target.getId();
        } else if (!submissionRepository.existsByProjectIdAndStatus(projectId, SubmissionStatus.APPROVED)) {
            throw new BusinessException(
                    "At least one work submission must be approved before completing the project.",
                    HttpStatus.CONFLICT
            );
        }

        int previousPercentage = project.getProgressPercentage();
        if (previousPercentage != 100 || (request != null && request.submissionId() != null)) {
            progressHistoryRepository.save(new ProjectProgressHistory(
                    project.getId(),
                    finalSubmissionId,
                    actorUserId,
                    previousPercentage,
                    100,
                    feedback != null ? feedback : "Final deliverable approved and project marked completed.",
                    now
            ));
        }

        project.markCompleted(actorUserId, finalSubmissionId, now);
        Project saved = projectRepository.save(project);

        Task task = taskRepository.findByIdForUpdate(project.getTaskId())
                .orElseThrow(() -> new ResourceNotFoundException("Linked task not found."));
        task.markCompleted();
        taskRepository.save(task);

        auditService.record(
                actorUserId,
                Role.STUDENT.name(),
                AuditAction.PROJECT_COMPLETED,
                "PROJECT",
                saved.getId(),
                saved.getCollegeId(),
                ipAddress,
                Map.of("taskId", task.getId(), "submissionId", finalSubmissionId != null ? finalSubmissionId : 0L)
        );

        notificationService.notify(
                saved.getFreelancerUserId(),
                NotificationType.PROJECT_COMPLETED,
                "Final deliverable approved & project completed!",
                "Your work on \"" + saved.getTitle() + "\" has been approved as final. You can now submit a review and track payment confirmation.",
                "/pages/project-detail.html?id=" + saved.getId()
        );

        return toResponse(saved);
    }

    @Transactional
    public ProjectResponse cancelProject(
            Long projectId,
            Long actorUserId,
            CancelProjectRequest request,
            String ipAddress
    ) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Project project = projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.getCreatorUserId().equals(actorUserId)) {
            throw new BusinessException("Only the task creator can cancel an active project.", HttpStatus.FORBIDDEN);
        }

        project.cancel(request.reason().trim());
        Project saved = projectRepository.save(project);

        Task task = taskRepository.findByIdForUpdate(project.getTaskId())
                .orElseThrow(() -> new ResourceNotFoundException("Linked task not found."));
        task.cancel();
        taskRepository.save(task);

        auditService.record(
                actorUserId,
                Role.STUDENT.name(),
                AuditAction.PROJECT_CANCELLED,
                "PROJECT",
                saved.getId(),
                saved.getCollegeId(),
                ipAddress,
                Map.of("taskId", saved.getTaskId(), "reason", request.reason().trim())
        );

        notificationService.notify(
                saved.getFreelancerUserId(),
                NotificationType.PROJECT_CANCELLED,
                "Project cancelled by creator",
                "Project \"" + saved.getTitle() + "\" was cancelled: " + request.reason().trim(),
                "/pages/project-detail.html?id=" + saved.getId()
        );

        return toResponse(saved);
    }

    public void assertParticipant(Project project, Long actorUserId) {
        if (!project.isParticipant(actorUserId)) {
            throw new BusinessException("Only project participants can access this project.", HttpStatus.FORBIDDEN);
        }
    }

    private Page<ProjectResponse> mapPageToResponses(Page<Project> page) {
        List<Project> items = page.getContent();
        if (items.isEmpty()) {
            return Page.empty(page.getPageable());
        }
        Set<Long> userIds = new HashSet<>();
        Set<Long> collegeIds = new HashSet<>();
        Set<Long> submissionIds = new HashSet<>();
        List<Long> projectIds = items.stream().map(Project::getId).toList();
        for (Project project : items) {
            userIds.add(project.getCreatorUserId());
            userIds.add(project.getFreelancerUserId());
            if (project.getProgressApprovedByUserId() != null) {
                userIds.add(project.getProgressApprovedByUserId());
            }
            if (project.getLastApprovedSubmissionId() != null) {
                submissionIds.add(project.getLastApprovedSubmissionId());
            }
            collegeIds.add(project.getCollegeId());
        }
        Map<Long, String> names = new HashMap<>();
        studentProfileRepository.findAllById(userIds).forEach(p -> names.put(p.getUserId(), p.getFullName()));
        Map<Long, String> colleges = collegeRepository.findAllById(collegeIds).stream()
                .collect(Collectors.toMap(College::getId, College::getName));
        Map<Long, PaymentRecord> paymentsByProject = paymentRecordRepository.findByProjectIdIn(projectIds).stream()
                .collect(Collectors.toMap(PaymentRecord::getProjectId, pr -> pr, (a, b) -> a));
        Map<Long, String> submissionTitles = new HashMap<>();
        if (!submissionIds.isEmpty()) {
            submissionRepository.findAllById(submissionIds)
                    .forEach(s -> submissionTitles.put(s.getId(), s.getTitle()));
        }

        return page.map(project -> {
            PaymentRecord pr = paymentsByProject.get(project.getId());
            String lastSubTitle = project.getLastApprovedSubmissionId() != null
                    ? submissionTitles.get(project.getLastApprovedSubmissionId())
                    : null;
            String approverName = project.getProgressApprovedByUserId() != null
                    ? names.getOrDefault(project.getProgressApprovedByUserId(), "Creator")
                    : null;
            return ProjectResponse.from(
                    project,
                    names.getOrDefault(project.getCreatorUserId(), "Creator"),
                    names.getOrDefault(project.getFreelancerUserId(), "Freelancer"),
                    colleges.getOrDefault(project.getCollegeId(), "College"),
                    pr != null ? pr.getStatus() : PaymentStatus.UNPAID,
                    pr != null ? pr.getPaidAmount() : BigDecimal.ZERO,
                    lastSubTitle,
                    approverName
            );
        });
    }

    private ProjectResponse toResponse(Project project) {
        Set<Long> userIds = new HashSet<>(List.of(project.getCreatorUserId(), project.getFreelancerUserId()));
        if (project.getProgressApprovedByUserId() != null) {
            userIds.add(project.getProgressApprovedByUserId());
        }
        Map<Long, String> names = new HashMap<>();
        studentProfileRepository.findAllById(userIds)
                .forEach(p -> names.put(p.getUserId(), p.getFullName()));
        String collegeName = collegeRepository.findById(project.getCollegeId())
                .map(College::getName)
                .orElse("College");
        PaymentRecord pr = paymentRecordRepository.findByProjectId(project.getId()).orElse(null);
        String lastSubTitle = project.getLastApprovedSubmissionId() != null
                ? submissionRepository.findById(project.getLastApprovedSubmissionId()).map(Submission::getTitle).orElse(null)
                : null;
        String approverName = project.getProgressApprovedByUserId() != null
                ? names.getOrDefault(project.getProgressApprovedByUserId(), "Creator")
                : null;
        return ProjectResponse.from(
                project,
                names.getOrDefault(project.getCreatorUserId(), "Creator"),
                names.getOrDefault(project.getFreelancerUserId(), "Freelancer"),
                collegeName,
                pr != null ? pr.getStatus() : PaymentStatus.UNPAID,
                pr != null ? pr.getPaidAmount() : BigDecimal.ZERO,
                lastSubTitle,
                approverName
        );
    }
}
