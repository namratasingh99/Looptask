package com.looptask.task.dto;

import com.looptask.common.validation.ValidHttpUrl;
import com.looptask.task.TaskCategory;
import com.looptask.task.TaskType;
import com.looptask.task.TaskVisibility;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Validated request to update an OPEN freelance task owned by the current student.
 */
public record UpdateTaskRequest(
        @NotBlank(message = "Task title is required.")
        @Size(min = 5, max = 160, message = "Task title must be between 5 and 160 characters.")
        String title,

        @NotBlank(message = "Task description is required.")
        @Size(min = 20, max = 6000, message = "Task description must be between 20 and 6000 characters.")
        String description,

        @NotNull(message = "Task category is required.")
        TaskCategory category,

        @NotNull(message = "Task type is required.")
        TaskType taskType,

        @NotNull(message = "Minimum budget is required.")
        @DecimalMin(value = "0.00", message = "Budget must be zero or positive.")
        BigDecimal budgetMin,

        @DecimalMin(value = "0.00", message = "Maximum budget must be zero or positive.")
        BigDecimal budgetMax,

        @Future(message = "Deadline must be in the future.")
        Instant deadline,

        TaskVisibility visibility,

        @ValidHttpUrl
        @Size(max = 500, message = "Attachment URL must not exceed 500 characters.")
        String attachmentUrl,

        @Size(max = 15, message = "You can select at most 15 skills for a task.")
        List<Long> skillIds
) {
}
