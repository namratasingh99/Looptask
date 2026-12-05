package com.looptask.skill;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SkillRepository extends JpaRepository<Skill, Long> {

    Optional<Skill> findByNameIgnoreCase(String name);

    Optional<Skill> findBySlugIgnoreCase(String slug);

    List<Skill> findAllByOrderByNameAsc();

    @Query("""
            SELECT s FROM Skill s
            WHERE (:q IS NULL OR :q = ''
                   OR LOWER(s.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(s.category) LIKE LOWER(CONCAT('%', :q, '%')))
            ORDER BY s.name ASC
            """)
    List<Skill> searchCatalog(@Param("q") String query);
}
