package com.looptask.skill.dto;

import com.looptask.skill.SkillProficiency;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request to attach an existing catalog skill or custom skill to the student's profile.
 */
public record AddStudentSkillRequest(
        Long skillId,

        @Size(min = 2, max = 80, message = "Custom skill name must be between 2 and 80 characters.")
        String customSkillName,

        @Size(max = 60, message = "Skill category must not exceed 60 characters.")
        String category,

        @NotNull(message = "Skill proficiency is required.")
        SkillProficiency proficiency,

        @Min(value = 0, message = "Years of experience cannot be negative.")
        @Max(value = 20, message = "Years of experience cannot exceed 20.")
        Integer yearsExperience
) {
}
