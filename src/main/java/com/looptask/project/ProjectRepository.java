package com.looptask.project;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    boolean existsByTaskId(Long taskId);

    Optional<Project> findByTaskId(Long taskId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Project p WHERE p.id = :id")
    Optional<Project> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            SELECT p FROM Project p
            WHERE (p.creatorUserId = :userId OR p.freelancerUserId = :userId)
              AND (:status IS NULL OR p.status = :status)
            ORDER BY p.updatedAt DESC
            """)
    Page<Project> findForParticipant(
            @Param("userId") Long userId,
            @Param("status") ProjectStatus status,
            Pageable pageable
    );

    @Query("""
            SELECT p FROM Project p
            WHERE p.creatorUserId = :userId
              AND (:status IS NULL OR p.status = :status)
            ORDER BY p.updatedAt DESC
            """)
    Page<Project> findByCreator(
            @Param("userId") Long userId,
            @Param("status") ProjectStatus status,
            Pageable pageable
    );

    @Query("""
            SELECT p FROM Project p
            WHERE p.freelancerUserId = :userId
              AND (:status IS NULL OR p.status = :status)
            ORDER BY p.updatedAt DESC
            """)
    Page<Project> findByFreelancer(
            @Param("userId") Long userId,
            @Param("status") ProjectStatus status,
            Pageable pageable
    );

    @Query("""
            SELECT COUNT(p) FROM Project p
            WHERE (p.creatorUserId = :userId OR p.freelancerUserId = :userId)
              AND p.status IN ('IN_PROGRESS', 'SUBMITTED', 'REVISION_REQUESTED')
            """)
    long countActiveForUser(@Param("userId") Long userId);

    @Query("""
            SELECT COUNT(p) FROM Project p
            WHERE (p.creatorUserId = :userId OR p.freelancerUserId = :userId)
              AND p.status = 'COMPLETED'
            """)
    long countCompletedForUser(@Param("userId") Long userId);

    long countByCollegeId(Long collegeId);

    long countByCollegeIdAndStatus(Long collegeId, ProjectStatus status);

    long countByStatus(ProjectStatus status);
}
