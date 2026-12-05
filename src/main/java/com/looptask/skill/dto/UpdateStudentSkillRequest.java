package com.looptask.skill.dto;

import com.looptask.skill.SkillProficiency;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Request to update proficiency or experience for an existing skill on a student profile.
 */
public record UpdateStudentSkillRequest(
        @NotNull(message = "Skill proficiency is required.")
        SkillProficiency proficiency,

        @Min(value = 0, message = "Years of experience cannot be negative.")
        @Max(value = 20, message = "Years of experience cannot exceed 20.")
        Integer yearsExperience
) {
}
