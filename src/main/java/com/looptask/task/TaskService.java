package com.looptask.task;

import com.looptask.audit.AuditAction;
import com.looptask.audit.AuditService;
import com.looptask.college.College;
import com.looptask.college.CollegeRepository;
import com.looptask.common.PageResponse;
import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.security.CustomUserDetails;
import com.looptask.skill.Skill;
import com.looptask.skill.SkillRepository;
import com.looptask.student.CollegeVerificationGuard;
import com.looptask.student.CollegeVerificationStatus;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.task.dto.CreateTaskRequest;
import com.looptask.task.dto.FeaturedTaskResponse;
import com.looptask.task.dto.TaskResponse;
import com.looptask.task.dto.UpdateTaskRequest;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Manages task creation, updates, lifecycle transitions, search, and college visibility rules.
 */
@Service
public class TaskService {

    private final TaskRepository taskRepository;
    private final SkillRepository skillRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final CollegeRepository collegeRepository;
    private final CollegeVerificationGuard collegeVerificationGuard;
    private final AuditService auditService;

    public TaskService(
            TaskRepository taskRepository,
            SkillRepository skillRepository,
            StudentProfileRepository studentProfileRepository,
            CollegeRepository collegeRepository,
            CollegeVerificationGuard collegeVerificationGuard,
            AuditService auditService
    ) {
        this.taskRepository = taskRepository;
        this.skillRepository = skillRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.collegeRepository = collegeRepository;
        this.collegeVerificationGuard = collegeVerificationGuard;
        this.auditService = auditService;
    }

    @Transactional
    public TaskResponse createTask(Long creatorUserId, CreateTaskRequest request, String ipAddress) {
        StudentProfile creator = collegeVerificationGuard.requireVerifiedStudent(creatorUserId);
        validateBudgetRange(request.budgetMin(), request.budgetMax());
        Set<Skill> skills = resolveSkills(request.skillIds());

        Task task = new Task(
                creatorUserId,
                creator.getUser().getCollegeId(),
                request.title().trim(),
                request.description().trim(),
                request.category(),
                request.taskType(),
                request.budgetMin(),
                request.budgetMax(),
                request.deadline(),
                request.visibility(),
                trimOrNull(request.attachmentUrl()),
                skills
        );
        Task saved = taskRepository.save(task);
        auditService.record(
                creatorUserId,
                Role.STUDENT.name(),
                AuditAction.TASK_CREATED,
                "TASK",
                saved.getId(),
                saved.getCollegeId(),
                ipAddress,
                Map.of("visibility", saved.getVisibility().name(), "category", saved.getCategory().name())
        );

        String collegeName = resolveCollegeName(saved.getCollegeId());
        return TaskResponse.from(saved, creator.getFullName(), collegeName);
    }

    @Transactional
    public TaskResponse updateTask(Long taskId, Long actorUserId, UpdateTaskRequest request) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Task task = taskRepository.findWithSkillsById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));
        assertCreatorOwnership(task, actorUserId);
        validateBudgetRange(request.budgetMin(), request.budgetMax());
        Set<Skill> skills = resolveSkills(request.skillIds());

        task.updateDetails(
                request.title().trim(),
                request.description().trim(),
                request.category(),
                request.taskType(),
                request.budgetMin(),
                request.budgetMax(),
                request.deadline(),
                request.visibility(),
                trimOrNull(request.attachmentUrl()),
                skills
        );
        Task saved = taskRepository.save(task);
        return toResponse(saved);
    }

    @Transactional
    public TaskResponse closeTask(Long taskId, Long actorUserId, String ipAddress) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Task task = taskRepository.findWithSkillsById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));
        assertCreatorOwnership(task, actorUserId);
        task.close();
        Task saved = taskRepository.save(task);
        auditService.record(
                actorUserId, Role.STUDENT.name(), AuditAction.TASK_STATUS_CHANGED,
                "TASK", saved.getId(), saved.getCollegeId(), ipAddress,
                Map.of("status", saved.getStatus().name())
        );
        return toResponse(saved);
    }

    @Transactional
    public TaskResponse cancelTask(Long taskId, Long actorUserId, String ipAddress) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Task task = taskRepository.findWithSkillsById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));
        assertCreatorOwnership(task, actorUserId);
        if (task.getStatus() == TaskStatus.IN_PROGRESS) {
            throw new BusinessException(
                    "In-progress tasks must be cancelled through their active project.",
                    HttpStatus.CONFLICT
            );
        }
        task.cancel();
        Task saved = taskRepository.save(task);
        auditService.record(
                actorUserId, Role.STUDENT.name(), AuditAction.TASK_STATUS_CHANGED,
                "TASK", saved.getId(), saved.getCollegeId(), ipAddress,
                Map.of("status", saved.getStatus().name())
        );
        return toResponse(saved);
    }

    @Transactional
    public void deleteTask(Long taskId, Long actorUserId) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Task task = taskRepository.findWithSkillsById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));
        assertCreatorOwnership(task, actorUserId);
        if (task.getStatus() != TaskStatus.OPEN || task.getApplicationCount() > 0) {
            throw new BusinessException(
                    "Only OPEN tasks with zero applications can be deleted. Close or cancel the task instead.",
                    HttpStatus.CONFLICT
            );
        }
        taskRepository.delete(task);
    }

    @Transactional(readOnly = true)
    public TaskResponse getTask(Long taskId, CustomUserDetails viewer) {
        Task task = taskRepository.findWithSkillsById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));
        assertCanViewTask(task, viewer);
        return toResponse(task);
    }

    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> browseTasks(
            CustomUserDetails viewer,
            String query,
            TaskCategory category,
            TaskType taskType,
            Long skillId,
            Long collegeId,
            TaskVisibility visibility,
            TaskStatus status,
            BigDecimal minBudget,
            BigDecimal maxBudget,
            String sortKey,
            int page,
            int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        Pageable pageable = PageRequest.of(safePage, safeSize, resolveSort(sortKey));
        Long verifiedStudentCollegeId = resolveVerifiedViewerCollegeId(viewer);
        boolean isSuperAdmin = viewer.getRole() == Role.SUPER_ADMIN;

        Specification<Task> spec = (root, criteriaQuery, cb) -> {
            criteriaQuery.distinct(true);
            List<Predicate> predicates = new ArrayList<>();

            if (!isSuperAdmin) {
                if (verifiedStudentCollegeId != null) {
                    predicates.add(cb.or(
                            cb.equal(root.get("visibility"), TaskVisibility.ALL_COLLEGES),
                            cb.and(
                                    cb.equal(root.get("visibility"), TaskVisibility.MY_COLLEGE),
                                    cb.equal(root.get("collegeId"), verifiedStudentCollegeId)
                            ),
                            cb.equal(root.get("creatorUserId"), viewer.getUserId())
                    ));
                } else {
                    predicates.add(cb.or(
                            cb.equal(root.get("visibility"), TaskVisibility.ALL_COLLEGES),
                            cb.equal(root.get("creatorUserId"), viewer.getUserId())
                    ));
                }
            }

            TaskStatus effectiveStatus = status != null ? status : TaskStatus.OPEN;
            predicates.add(cb.equal(root.get("status"), effectiveStatus));

            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }
            if (taskType != null) {
                predicates.add(cb.equal(root.get("taskType"), taskType));
            }
            if (collegeId != null) {
                predicates.add(cb.equal(root.get("collegeId"), collegeId));
            }
            if (visibility != null) {
                predicates.add(cb.equal(root.get("visibility"), visibility));
            }
            if (minBudget != null) {
                predicates.add(cb.greaterThanOrEqualTo(
                        cb.coalesce(root.get("budgetMax"), root.get("budgetMin")), minBudget));
            }
            if (maxBudget != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("budgetMin"), maxBudget));
            }
            if (skillId != null) {
                Join<Task, Skill> skillJoin = root.join("requiredSkills", JoinType.INNER);
                predicates.add(cb.equal(skillJoin.get("id"), skillId));
            }
            if (StringUtils.hasText(query)) {
                String pattern = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)
                ));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<Task> taskPage = taskRepository.findAll(spec, pageable);
        return PageResponse.from(mapPageToResponses(taskPage));
    }

    @Transactional(readOnly = true)
    public List<FeaturedTaskResponse> listFeaturedPublicTasks() {
        Page<Task> page = taskRepository.findByStatusAndVisibilityOrderByCreatedAtDesc(
                TaskStatus.OPEN,
                TaskVisibility.ALL_COLLEGES,
                PageRequest.of(0, 4)
        );
        List<Task> tasks = page.getContent();
        if (tasks.isEmpty()) {
            return List.of();
        }
        List<Long> taskIds = tasks.stream().map(Task::getId).toList();
        Map<Long, Task> hydrated = taskRepository.findWithSkillsByIdIn(taskIds).stream()
                .collect(Collectors.toMap(Task::getId, t -> t));
        Set<Long> collegeIds = tasks.stream().map(Task::getCollegeId).collect(Collectors.toSet());
        Map<Long, String> collegeNames = new HashMap<>();
        collegeRepository.findAllById(collegeIds).forEach(c -> collegeNames.put(c.getId(), c.getName()));

        return tasks.stream()
                .map(t -> hydrated.getOrDefault(t.getId(), t))
                .map(t -> FeaturedTaskResponse.from(t, collegeNames.getOrDefault(t.getCollegeId(), "Campus")))
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> listMyTasks(Long studentUserId, TaskStatus status, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        Pageable pageable = PageRequest.of(safePage, safeSize);
        Page<Task> taskPage = status != null
                ? taskRepository.findByCreatorUserIdAndStatusOrderByCreatedAtDesc(studentUserId, status, pageable)
                : taskRepository.findByCreatorUserIdOrderByCreatedAtDesc(studentUserId, pageable);
        return PageResponse.from(mapPageToResponses(taskPage));
    }

    public void assertCanViewTask(Task task, CustomUserDetails viewer) {
        if (task.getVisibility() == TaskVisibility.ALL_COLLEGES) {
            return;
        }
        if (viewer.getRole() == Role.SUPER_ADMIN || task.getCreatorUserId().equals(viewer.getUserId())) {
            return;
        }
        Long viewerCollegeId = resolveVerifiedViewerCollegeId(viewer);
        if (viewerCollegeId == null || !viewerCollegeId.equals(task.getCollegeId())) {
            throw new BusinessException(
                    "This task is restricted to verified members of the posting college.",
                    HttpStatus.FORBIDDEN
            );
        }
    }

    private Long resolveVerifiedViewerCollegeId(CustomUserDetails viewer) {
        if (viewer.getRole() == Role.COLLEGE_ADMIN) {
            return viewer.getCollegeId();
        }
        if (viewer.getRole() == Role.STUDENT) {
            return studentProfileRepository.findWithUserByUserId(viewer.getUserId())
                    .filter(p -> p.getUser().getAccountStatus() == AccountStatus.ACTIVE
                            && p.getUser().isEmailVerified()
                            && p.getCollegeVerificationStatus() == CollegeVerificationStatus.VERIFIED)
                    .map(p -> p.getUser().getCollegeId())
                    .orElse(null);
        }
        return null;
    }

    private void assertCreatorOwnership(Task task, Long actorUserId) {
        if (!task.getCreatorUserId().equals(actorUserId)) {
            throw new BusinessException("Only the task creator can modify this task.", HttpStatus.FORBIDDEN);
        }
    }

    private void validateBudgetRange(BigDecimal min, BigDecimal max) {
        if (max != null && max.compareTo(min) < 0) {
            throw new BusinessException("Maximum budget must be greater than or equal to minimum budget.",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private Set<Skill> resolveSkills(List<Long> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) {
            return Set.of();
        }
        List<Long> distinctIds = skillIds.stream().distinct().toList();
        List<Skill> found = skillRepository.findAllById(distinctIds);
        if (found.size() != distinctIds.size()) {
            throw new ResourceNotFoundException("One or more selected skills were not found.");
        }
        return new LinkedHashSet<>(found);
    }

    private Page<TaskResponse> mapPageToResponses(Page<Task> page) {
        List<Task> tasks = page.getContent();
        if (tasks.isEmpty()) {
            return Page.empty(page.getPageable());
        }
        List<Long> taskIds = tasks.stream().map(Task::getId).toList();
        Map<Long, Task> hydratedById = new HashMap<>();
        taskRepository.findWithSkillsByIdIn(taskIds).forEach(t -> hydratedById.put(t.getId(), t));

        Set<Long> creatorIds = tasks.stream().map(Task::getCreatorUserId).collect(Collectors.toSet());
        Set<Long> collegeIds = tasks.stream().map(Task::getCollegeId).collect(Collectors.toSet());

        Map<Long, String> creatorNames = new HashMap<>();
        studentProfileRepository.findAllById(creatorIds)
                .forEach(p -> creatorNames.put(p.getUserId(), p.getFullName()));
        Map<Long, String> collegeNames = new HashMap<>();
        collegeRepository.findAllById(collegeIds)
                .forEach(c -> collegeNames.put(c.getId(), c.getName()));

        return page.map(task -> {
            Task hydrated = hydratedById.getOrDefault(task.getId(), task);
            return TaskResponse.from(
                    hydrated,
                    creatorNames.getOrDefault(hydrated.getCreatorUserId(), "Student"),
                    collegeNames.getOrDefault(hydrated.getCollegeId(), "College")
            );
        });
    }

    private TaskResponse toResponse(Task task) {
        String creatorName = studentProfileRepository.findById(task.getCreatorUserId())
                .map(StudentProfile::getFullName)
                .orElse("Student");
        return TaskResponse.from(task, creatorName, resolveCollegeName(task.getCollegeId()));
    }

    private String resolveCollegeName(Long collegeId) {
        return collegeRepository.findById(collegeId).map(College::getName).orElse("College");
    }

    private Sort resolveSort(String sortKey) {
        if ("budget_high".equalsIgnoreCase(sortKey)) {
            return Sort.by(Sort.Direction.DESC, "budgetMin");
        }
        if ("budget_low".equalsIgnoreCase(sortKey)) {
            return Sort.by(Sort.Direction.ASC, "budgetMin");
        }
        if ("deadline".equalsIgnoreCase(sortKey)) {
            return Sort.by(Sort.Direction.ASC, "deadline").and(Sort.by(Sort.Direction.DESC, "createdAt"));
        }
        return Sort.by(Sort.Direction.DESC, "createdAt");
    }

    private String trimOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
