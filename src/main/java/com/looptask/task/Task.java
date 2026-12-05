package com.looptask.task;

import com.looptask.common.exception.BusinessException;
import com.looptask.skill.Skill;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Freelance task posted by a college-verified student.
 */
@Entity
@Table(name = "tasks")
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "creator_user_id", nullable = false)
    private Long creatorUserId;

    @Column(name = "college_id", nullable = false)
    private Long collegeId;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 40)
    private TaskCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "task_type", nullable = false, length = 20)
    private TaskType taskType;

    @Column(name = "budget_min", nullable = false, precision = 10, scale = 2)
    private BigDecimal budgetMin;

    @Column(name = "budget_max", precision = 10, scale = 2)
    private BigDecimal budgetMax;

    @Column(name = "currency", nullable = false, length = 10)
    private String currency = "INR";

    @Column(name = "deadline")
    private Instant deadline;

    @Enumerated(EnumType.STRING)
    @Column(name = "visibility", nullable = false, length = 20)
    private TaskVisibility visibility = TaskVisibility.ALL_COLLEGES;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TaskStatus status = TaskStatus.OPEN;

    @Column(name = "attachment_url", length = 500)
    private String attachmentUrl;

    @Column(name = "application_count", nullable = false)
    private int applicationCount = 0;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "task_skills",
            joinColumns = @JoinColumn(name = "task_id"),
            inverseJoinColumns = @JoinColumn(name = "skill_id")
    )
    @OrderBy("name ASC")
    private Set<Skill> requiredSkills = new LinkedHashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Task() {
    }

    public Task(
            Long creatorUserId,
            Long collegeId,
            String title,
            String description,
            TaskCategory category,
            TaskType taskType,
            BigDecimal budgetMin,
            BigDecimal budgetMax,
            Instant deadline,
            TaskVisibility visibility,
            String attachmentUrl,
            Set<Skill> requiredSkills
    ) {
        this.creatorUserId = creatorUserId;
        this.collegeId = collegeId;
        this.title = title;
        this.description = description;
        this.category = category;
        this.taskType = taskType;
        this.budgetMin = budgetMin;
        this.budgetMax = budgetMax;
        this.currency = "INR";
        this.deadline = deadline;
        this.visibility = visibility != null ? visibility : TaskVisibility.ALL_COLLEGES;
        this.status = TaskStatus.OPEN;
        this.attachmentUrl = attachmentUrl;
        if (requiredSkills != null) {
            this.requiredSkills = new LinkedHashSet<>(requiredSkills);
        }
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getCreatorUserId() {
        return creatorUserId;
    }

    public Long getCollegeId() {
        return collegeId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public TaskCategory getCategory() {
        return category;
    }

    public TaskType getTaskType() {
        return taskType;
    }

    public BigDecimal getBudgetMin() {
        return budgetMin;
    }

    public BigDecimal getBudgetMax() {
        return budgetMax;
    }

    public String getCurrency() {
        return currency;
    }

    public Instant getDeadline() {
        return deadline;
    }

    public TaskVisibility getVisibility() {
        return visibility;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public String getAttachmentUrl() {
        return attachmentUrl;
    }

    public int getApplicationCount() {
        return applicationCount;
    }

    public Set<Skill> getRequiredSkills() {
        return requiredSkills;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void updateDetails(
            String title,
            String description,
            TaskCategory category,
            TaskType taskType,
            BigDecimal budgetMin,
            BigDecimal budgetMax,
            Instant deadline,
            TaskVisibility visibility,
            String attachmentUrl,
            Set<Skill> requiredSkills
    ) {
        if (this.status != TaskStatus.OPEN) {
            throw new BusinessException("Only OPEN tasks can be edited.", HttpStatus.CONFLICT);
        }
        this.title = title;
        this.description = description;
        this.category = category;
        this.taskType = taskType;
        this.budgetMin = budgetMin;
        this.budgetMax = budgetMax;
        this.deadline = deadline;
        this.visibility = visibility != null ? visibility : this.visibility;
        this.attachmentUrl = attachmentUrl;
        this.requiredSkills.clear();
        if (requiredSkills != null) {
            this.requiredSkills.addAll(requiredSkills);
        }
    }

    public void incrementApplicationCount() {
        this.applicationCount++;
    }

    public void decrementApplicationCount() {
        if (this.applicationCount > 0) {
            this.applicationCount--;
        }
    }

    public void markInProgress() {
        if (this.status != TaskStatus.OPEN) {
            throw new BusinessException("Only OPEN tasks can move to IN_PROGRESS.", HttpStatus.CONFLICT);
        }
        this.status = TaskStatus.IN_PROGRESS;
    }

    public void markCompleted() {
        if (this.status != TaskStatus.IN_PROGRESS) {
            throw new BusinessException("Only IN_PROGRESS tasks can be completed.", HttpStatus.CONFLICT);
        }
        this.status = TaskStatus.COMPLETED;
    }

    public void close() {
        if (this.status != TaskStatus.OPEN) {
            throw new BusinessException("Only OPEN tasks can be closed.", HttpStatus.CONFLICT);
        }
        this.status = TaskStatus.CLOSED;
    }

    public void cancel() {
        if (this.status == TaskStatus.COMPLETED || this.status == TaskStatus.CANCELLED) {
            throw new BusinessException("Completed or already cancelled tasks cannot be cancelled.", HttpStatus.CONFLICT);
        }
        this.status = TaskStatus.CANCELLED;
    }
}
