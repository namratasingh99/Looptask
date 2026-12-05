package com.looptask.application;

import com.looptask.application.dto.AcceptApplicationResponse;
import com.looptask.application.dto.ApplicationResponse;
import com.looptask.application.dto.ApplyTaskRequest;
import com.looptask.college.College;
import com.looptask.college.CollegeRepository;
import com.looptask.common.PageResponse;
import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.notification.NotificationService;
import com.looptask.notification.NotificationType;
import com.looptask.project.Project;
import com.looptask.project.ProjectRepository;
import com.looptask.project.dto.ProjectResponse;
import com.looptask.student.CollegeVerificationGuard;
import com.looptask.student.CollegeVerificationStatus;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.task.Task;
import com.looptask.task.TaskRepository;
import com.looptask.task.TaskStatus;
import com.looptask.task.TaskVisibility;
import com.looptask.audit.AuditAction;
import com.looptask.audit.AuditService;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Manages task proposals, withdrawals, rejections, and atomic single-winner acceptance.
 */
@Service
public class ApplicationService {

    private final ApplicationRepository applicationRepository;
    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final CollegeRepository collegeRepository;
    private final CollegeVerificationGuard collegeVerificationGuard;
    private final AuditService auditService;
    private final NotificationService notificationService;

    public ApplicationService(
            ApplicationRepository applicationRepository,
            TaskRepository taskRepository,
            ProjectRepository projectRepository,
            StudentProfileRepository studentProfileRepository,
            CollegeRepository collegeRepository,
            CollegeVerificationGuard collegeVerificationGuard,
            AuditService auditService,
            NotificationService notificationService
    ) {
        this.applicationRepository = applicationRepository;
        this.taskRepository = taskRepository;
        this.projectRepository = projectRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.collegeRepository = collegeRepository;
        this.collegeVerificationGuard = collegeVerificationGuard;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    @Transactional
    public ApplicationResponse applyToTask(Long taskId, Long applicantUserId, ApplyTaskRequest request) {
        StudentProfile applicant = collegeVerificationGuard.requireVerifiedStudent(applicantUserId);
        Task task = taskRepository.findByIdForUpdate(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));

        if (Objects.equals(task.getCreatorUserId(), applicantUserId)) {
            throw new BusinessException("You cannot apply to your own task.", HttpStatus.FORBIDDEN);
        }
        if (task.getStatus() != TaskStatus.OPEN) {
            throw new BusinessException("Applications are only accepted for OPEN tasks.", HttpStatus.CONFLICT);
        }
        if (task.getVisibility() == TaskVisibility.MY_COLLEGE
                && !Objects.equals(task.getCollegeId(), applicant.getUser().getCollegeId())) {
            throw new BusinessException(
                    "This task is restricted to students verified with the posting college.",
                    HttpStatus.FORBIDDEN
            );
        }

        String coverLetter = request.coverLetter().trim();
        String portfolioNote = trimOrNull(request.portfolioNote());

        Application existing = applicationRepository.findByTaskIdAndApplicantUserId(taskId, applicantUserId)
                .orElse(null);

        Application saved;
        if (existing != null) {
            existing.resubmit(request.proposedAmount(), request.estimatedDays(), coverLetter, portfolioNote);
            saved = applicationRepository.save(existing);
        } else {
            saved = applicationRepository.save(new Application(
                    taskId,
                    applicantUserId,
                    request.proposedAmount(),
                    request.estimatedDays(),
                    coverLetter,
                    portfolioNote
            ));
        }

        task.incrementApplicationCount();
        taskRepository.save(task);

        notificationService.notify(
                task.getCreatorUserId(),
                NotificationType.APPLICATION_RECEIVED,
                "New task application received",
                applicant.getFullName() + " applied to \"" + task.getTitle() + "\".",
                "/pages/task-detail.html?id=" + task.getId()
        );

        String collegeName = resolveCollegeName(applicant.getUser().getCollegeId(), applicant.getRequestedCollegeName());
        return ApplicationResponse.from(saved, task.getTitle(), task.getStatus(), applicant.getFullName(), collegeName);
    }

    @Transactional(readOnly = true)
    public PageResponse<ApplicationResponse> listTaskApplications(
            Long taskId,
            Long creatorUserId,
            int page,
            int size
    ) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));
        if (!task.getCreatorUserId().equals(creatorUserId)) {
            throw new BusinessException("Only the task creator can view applications for this task.",
                    HttpStatus.FORBIDDEN);
        }
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50));
        Page<Application> appPage = applicationRepository.findByTaskIdOrderByCreatedAtDesc(taskId, pageable);
        return PageResponse.from(mapPageToResponses(appPage, Map.of(task.getId(), task)));
    }

    @Transactional(readOnly = true)
    public PageResponse<ApplicationResponse> listMyApplications(
            Long applicantUserId,
            ApplicationStatus status,
            int page,
            int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50));
        Page<Application> appPage = status != null
                ? applicationRepository.findByApplicantUserIdAndStatusOrderByCreatedAtDesc(applicantUserId, status, pageable)
                : applicationRepository.findByApplicantUserIdOrderByCreatedAtDesc(applicantUserId, pageable);

        Set<Long> taskIds = appPage.getContent().stream().map(Application::getTaskId).collect(Collectors.toSet());
        Map<Long, Task> tasksById = taskIds.isEmpty()
                ? Map.of()
                : taskRepository.findAllById(taskIds).stream().collect(Collectors.toMap(Task::getId, t -> t));

        return PageResponse.from(mapPageToResponses(appPage, tasksById));
    }

    @Transactional
    public ApplicationResponse withdrawApplication(Long applicationId, Long actorUserId) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));
        if (!application.getApplicantUserId().equals(actorUserId)) {
            throw new BusinessException("Only the applicant can withdraw this application.", HttpStatus.FORBIDDEN);
        }
        Task task = taskRepository.findByIdForUpdate(application.getTaskId())
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));

        application.withdraw(Instant.now());
        Application saved = applicationRepository.save(application);
        task.decrementApplicationCount();
        taskRepository.save(task);
        return toResponse(saved, task);
    }

    @Transactional
    public ApplicationResponse rejectApplication(Long applicationId, Long actorUserId, String decisionNote) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));
        Task task = taskRepository.findByIdForUpdate(application.getTaskId())
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));
        if (!task.getCreatorUserId().equals(actorUserId)) {
            throw new BusinessException("Only the task creator can reject applications.", HttpStatus.FORBIDDEN);
        }
        application.reject(trimOrNull(decisionNote), Instant.now());
        Application saved = applicationRepository.save(application);
        notificationService.notify(
                saved.getApplicantUserId(),
                NotificationType.APPLICATION_DECISION,
                "Application update",
                "Your application for \"" + task.getTitle() + "\" was not selected.",
                "/pages/my-applications.html"
        );
        return toResponse(saved, task);
    }

    @Transactional
    public AcceptApplicationResponse acceptApplication(
            Long applicationId,
            Long actorUserId,
            String decisionNote,
            String ipAddress
    ) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));
        Task task = taskRepository.findByIdForUpdate(application.getTaskId())
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));

        if (!task.getCreatorUserId().equals(actorUserId)) {
            throw new BusinessException("Only the task creator can accept an application.", HttpStatus.FORBIDDEN);
        }
        if (task.getStatus() != TaskStatus.OPEN) {
            throw new BusinessException("This task is no longer OPEN for acceptance.", HttpStatus.CONFLICT);
        }
        if (projectRepository.existsByTaskId(task.getId())) {
            throw new BusinessException("A project has already been created for this task.", HttpStatus.CONFLICT);
        }

        StudentProfile applicantProfile = studentProfileRepository.findWithUserByUserId(application.getApplicantUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Applicant profile not found."));
        if (applicantProfile.getUser().getRole() != Role.STUDENT
                || applicantProfile.getUser().getAccountStatus() != AccountStatus.ACTIVE
                || !applicantProfile.getUser().isEmailVerified()
                || applicantProfile.getUser().getCollegeId() == null
                || applicantProfile.getCollegeVerificationStatus() != CollegeVerificationStatus.VERIFIED) {
            throw new BusinessException(
                    "This applicant is no longer active or college-verified and cannot be accepted.",
                    HttpStatus.CONFLICT
            );
        }
        if (task.getVisibility() == TaskVisibility.MY_COLLEGE
                && !Objects.equals(task.getCollegeId(), applicantProfile.getUser().getCollegeId())) {
            throw new BusinessException(
                    "Applicant no longer belongs to the posting college for this task.",
                    HttpStatus.CONFLICT
            );
        }

        Instant now = Instant.now();
        application.accept(trimOrNull(decisionNote), now);
        Application accepted = applicationRepository.saveAndFlush(application);

        applicationRepository.rejectCompetingPendingApplications(
                task.getId(),
                accepted.getId(),
                "Another applicant was selected for this task.",
                now
        );

        task.markInProgress();
        taskRepository.save(task);

        Project project = projectRepository.save(new Project(
                task.getId(),
                accepted.getId(),
                task.getCreatorUserId(),
                accepted.getApplicantUserId(),
                task.getCollegeId(),
                task.getTitle(),
                accepted.getProposedAmount(),
                task.getDeadline(),
                now
        ));

        auditService.record(
                actorUserId,
                Role.STUDENT.name(),
                AuditAction.APPLICATION_ACCEPTED,
                "PROJECT",
                project.getId(),
                task.getCollegeId(),
                ipAddress,
                Map.of(
                        "taskId", task.getId(),
                        "applicationId", accepted.getId(),
                        "freelancerUserId", accepted.getApplicantUserId()
                )
        );

        notificationService.notify(
                accepted.getApplicantUserId(),
                NotificationType.PROJECT_STARTED,
                "Application accepted!",
                "You were selected for \"" + task.getTitle() + "\". Your project workspace is ready.",
                "/pages/project-detail.html?id=" + project.getId()
        );

        ApplicationResponse appDto = toResponse(accepted, task);
        ProjectResponse projectDto = buildProjectResponse(project);
        return new AcceptApplicationResponse(appDto, projectDto);
    }

    private Page<ApplicationResponse> mapPageToResponses(Page<Application> page, Map<Long, Task> tasksById) {
        List<Application> items = page.getContent();
        if (items.isEmpty()) {
            return Page.empty(page.getPageable());
        }
        Set<Long> applicantIds = items.stream().map(Application::getApplicantUserId).collect(Collectors.toSet());
        Map<Long, StudentProfile> profiles = new HashMap<>();
        studentProfileRepository.findAllById(applicantIds).forEach(p -> profiles.put(p.getUserId(), p));

        Set<Long> collegeIds = new HashSet<>();
        for (StudentProfile profile : profiles.values()) {
            if (profile.getUser() != null && profile.getUser().getCollegeId() != null) {
                collegeIds.add(profile.getUser().getCollegeId());
            }
        }
        Map<Long, String> collegeNames = collegeIds.isEmpty()
                ? Map.of()
                : collegeRepository.findAllById(collegeIds).stream()
                        .collect(Collectors.toMap(College::getId, College::getName));

        return page.map(app -> {
            Task task = tasksById.get(app.getTaskId());
            StudentProfile profile = profiles.get(app.getApplicantUserId());
            String applicantName = profile != null ? profile.getFullName() : "Student";
            String collegeName = resolveProfileCollegeName(profile, collegeNames);
            return ApplicationResponse.from(
                    app,
                    task != null ? task.getTitle() : "Task",
                    task != null ? task.getStatus() : null,
                    applicantName,
                    collegeName
            );
        });
    }

    private ApplicationResponse toResponse(Application application, Task task) {
        StudentProfile applicant = studentProfileRepository.findWithUserByUserId(application.getApplicantUserId())
                .orElse(null);
        String name = applicant != null ? applicant.getFullName() : "Student";
        String collegeName = applicant != null
                ? resolveCollegeName(applicant.getUser().getCollegeId(), applicant.getRequestedCollegeName())
                : "College";
        return ApplicationResponse.from(application, task.getTitle(), task.getStatus(), name, collegeName);
    }

    private ProjectResponse buildProjectResponse(Project project) {
        Map<Long, String> names = new HashMap<>();
        studentProfileRepository.findAllById(List.of(project.getCreatorUserId(), project.getFreelancerUserId()))
                .forEach(p -> names.put(p.getUserId(), p.getFullName()));
        String collegeName = collegeRepository.findById(project.getCollegeId())
                .map(College::getName)
                .orElse("College");
        return ProjectResponse.from(
                project,
                names.getOrDefault(project.getCreatorUserId(), "Creator"),
                names.getOrDefault(project.getFreelancerUserId(), "Freelancer"),
                collegeName
        );
    }

    private String resolveProfileCollegeName(StudentProfile profile, Map<Long, String> collegeNames) {
        if (profile == null) {
            return "College";
        }
        Long cId = profile.getUser() != null ? profile.getUser().getCollegeId() : null;
        if (cId != null && collegeNames.containsKey(cId)) {
            return collegeNames.get(cId);
        }
        return profile.getRequestedCollegeName();
    }

    private String resolveCollegeName(Long collegeId, String fallback) {
        if (collegeId == null) {
            return fallback != null ? fallback : "College";
        }
        return collegeRepository.findById(collegeId).map(College::getName).orElse(fallback != null ? fallback : "College");
    }

    private String trimOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
