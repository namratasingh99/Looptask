package com.looptask.skill.dto;

import com.looptask.skill.Skill;

/**
 * Skill catalog item returned when browsing or autocompleting skills.
 */
public record SkillCatalogResponse(
        Long id,
        String name,
        String slug,
        String category
) {
    public static SkillCatalogResponse from(Skill skill) {
        return new SkillCatalogResponse(
                skill.getId(),
                skill.getName(),
                skill.getSlug(),
                skill.getCategory()
        );
    }
}
