package com.looptask.task;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TaskRepository extends JpaRepository<Task, Long>, JpaSpecificationExecutor<Task> {

    @Override
    Page<Task> findAll(Specification<Task> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"requiredSkills"})
    List<Task> findWithSkillsByIdIn(Collection<Long> ids);

    @EntityGraph(attributePaths = {"requiredSkills"})
    Optional<Task> findWithSkillsById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"requiredSkills"})
    @Query("SELECT t FROM Task t WHERE t.id = :id")
    Optional<Task> findByIdForUpdate(@Param("id") Long id);

    Page<Task> findByCreatorUserIdOrderByCreatedAtDesc(Long creatorUserId, Pageable pageable);

    Page<Task> findByCreatorUserIdAndStatusOrderByCreatedAtDesc(
            Long creatorUserId,
            TaskStatus status,
            Pageable pageable
    );

    Page<Task> findByStatusAndVisibilityOrderByCreatedAtDesc(
            TaskStatus status,
            TaskVisibility visibility,
            Pageable pageable
    );

    long countByCreatorUserId(Long creatorUserId);

    long countByCreatorUserIdAndStatus(Long creatorUserId, TaskStatus status);

    long countByCollegeId(Long collegeId);

    long countByCollegeIdAndStatus(Long collegeId, TaskStatus status);

    long countByStatus(TaskStatus status);
}
