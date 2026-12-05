package com.looptask.task.dto;

import com.looptask.skill.dto.SkillCatalogResponse;
import com.looptask.task.Task;
import com.looptask.task.TaskCategory;
import com.looptask.task.TaskStatus;
import com.looptask.task.TaskType;
import com.looptask.task.TaskVisibility;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Public-safe view of a marketplace task with creator name, college name, and required skills.
 */
public record TaskResponse(
        Long id,
        Long creatorUserId,
        String creatorName,
        Long collegeId,
        String collegeName,
        String title,
        String description,
        TaskCategory category,
        TaskType taskType,
        BigDecimal budgetMin,
        BigDecimal budgetMax,
        String currency,
        Instant deadline,
        TaskVisibility visibility,
        TaskStatus status,
        String attachmentUrl,
        int applicationCount,
        List<SkillCatalogResponse> skills,
        Instant createdAt,
        Instant updatedAt
) {
    public static TaskResponse from(Task task, String creatorName, String collegeName) {
        List<SkillCatalogResponse> skills = task.getRequiredSkills().stream()
                .map(SkillCatalogResponse::from)
                .toList();
        return new TaskResponse(
                task.getId(),
                task.getCreatorUserId(),
                creatorName,
                task.getCollegeId(),
                collegeName,
                task.getTitle(),
                task.getDescription(),
                task.getCategory(),
                task.getTaskType(),
                task.getBudgetMin(),
                task.getBudgetMax(),
                task.getCurrency(),
                task.getDeadline(),
                task.getVisibility(),
                task.getStatus(),
                task.getAttachmentUrl(),
                task.getApplicationCount(),
                skills,
                task.getCreatedAt(),
                task.getUpdatedAt()
        );
    }
}
