package com.looptask.task.dto;

import com.looptask.skill.dto.SkillCatalogResponse;
import com.looptask.task.Task;
import com.looptask.task.TaskCategory;
import com.looptask.task.TaskType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Anonymized open task showcase summary safe for the unauthenticated public landing page.
 * Never exposes student identities, user IDs, or MY_COLLEGE-restricted tasks.
 */
public record FeaturedTaskResponse(
        Long id,
        String collegeName,
        String title,
        TaskCategory category,
        TaskType taskType,
        BigDecimal budgetMin,
        BigDecimal budgetMax,
        String currency,
        Instant deadline,
        int applicationCount,
        List<SkillCatalogResponse> skills
) {
    public static FeaturedTaskResponse from(Task task, String collegeName) {
        return new FeaturedTaskResponse(
                task.getId(),
                collegeName,
                task.getTitle(),
                task.getCategory(),
                task.getTaskType(),
                task.getBudgetMin(),
                task.getBudgetMax(),
                task.getCurrency(),
                task.getDeadline(),
                task.getApplicationCount(),
                task.getRequiredSkills().stream().map(SkillCatalogResponse::from).toList()
        );
    }
}
