package com.looptask.skill.dto;

import com.looptask.skill.SkillProficiency;
import com.looptask.skill.StudentSkill;

/**
 * Skill attached to a student profile along with proficiency level.
 */
public record StudentSkillResponse(
        Long id,
        Long skillId,
        String name,
        String slug,
        String category,
        SkillProficiency proficiency,
        Integer yearsExperience
) {
    public static StudentSkillResponse from(StudentSkill studentSkill) {
        return new StudentSkillResponse(
                studentSkill.getId(),
                studentSkill.getSkill().getId(),
                studentSkill.getSkill().getName(),
                studentSkill.getSkill().getSlug(),
                studentSkill.getSkill().getCategory(),
                studentSkill.getProficiency(),
                studentSkill.getYearsExperience()
        );
    }
}
