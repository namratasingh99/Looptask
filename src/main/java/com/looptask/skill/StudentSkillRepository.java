package com.looptask.skill;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StudentSkillRepository extends JpaRepository<StudentSkill, Long> {

    @EntityGraph(attributePaths = {"skill"})
    List<StudentSkill> findByStudentUserIdOrderBySkillNameAsc(Long studentUserId);

    @EntityGraph(attributePaths = {"skill"})
    List<StudentSkill> findByStudentUserIdInOrderBySkillNameAsc(Collection<Long> studentUserIds);

    @EntityGraph(attributePaths = {"skill"})
    Optional<StudentSkill> findByStudentUserIdAndSkillId(Long studentUserId, Long skillId);

    boolean existsByStudentUserIdAndSkillId(Long studentUserId, Long skillId);

    @Modifying
    @Query("DELETE FROM StudentSkill ss WHERE ss.studentUserId = :studentUserId")
    int deleteAllByStudentUserId(@Param("studentUserId") Long studentUserId);
}
