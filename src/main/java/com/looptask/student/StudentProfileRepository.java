package com.looptask.student;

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

import java.util.Optional;

public interface StudentProfileRepository extends JpaRepository<StudentProfile, Long>,
        JpaSpecificationExecutor<StudentProfile> {

    @Override
    @EntityGraph(attributePaths = "user")
    Page<StudentProfile> findAll(Specification<StudentProfile> spec, Pageable pageable);

    @EntityGraph(attributePaths = "user")
    Optional<StudentProfile> findWithUserByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = "user")
    @Query("SELECT sp FROM StudentProfile sp WHERE sp.userId = :userId")
    Optional<StudentProfile> findWithUserByUserIdForUpdate(@Param("userId") Long userId);

    @EntityGraph(attributePaths = "user")
    Page<StudentProfile> findByUserCollegeIdOrderByCreatedAtDesc(Long collegeId, Pageable pageable);

    @EntityGraph(attributePaths = "user")
    Page<StudentProfile> findByUserCollegeIdAndCollegeVerificationStatusOrderByCreatedAtDesc(
            Long collegeId,
            CollegeVerificationStatus status,
            Pageable pageable
    );

    @EntityGraph(attributePaths = "user")
    Page<StudentProfile> findByUserCollegeIdAndCollegeVerificationStatusAndVerificationMethodOrderByCreatedAtDesc(
            Long collegeId,
            CollegeVerificationStatus status,
            VerificationMethod verificationMethod,
            Pageable pageable
    );

    @EntityGraph(attributePaths = "user")
    @Query("""
            SELECT sp FROM StudentProfile sp
            WHERE sp.userId IN (
                SELECT h.studentUserId
                FROM CollegeVerificationHistory h
                WHERE h.collegeId = :collegeId
                  AND h.action = com.looptask.college.CollegeVerificationAction.REVOKED
            )
              AND (sp.collegeVerificationStatus = com.looptask.student.CollegeVerificationStatus.REVOKED
                   OR sp.user.collegeId IS NULL
                   OR sp.user.collegeId <> :collegeId)
            ORDER BY sp.revokedAt DESC, sp.updatedAt DESC
            """)
    Page<StudentProfile> findRevokedStudentsByCollegeId(@Param("collegeId") Long collegeId, Pageable pageable);

    @EntityGraph(attributePaths = "user")
    Page<StudentProfile> findByUserCollegeIdIsNullOrderByCreatedAtDesc(Pageable pageable);

    long countByUserCollegeId(Long collegeId);

    long countByCollegeVerificationStatus(CollegeVerificationStatus status);

    long countByUserCollegeIdAndCollegeVerificationStatus(Long collegeId, CollegeVerificationStatus status);

    long countByUserCollegeIdAndCollegeVerificationStatusAndVerificationMethod(
            Long collegeId,
            CollegeVerificationStatus status,
            VerificationMethod verificationMethod
    );

    @Query("""
            SELECT COUNT(DISTINCT h.studentUserId)
            FROM CollegeVerificationHistory h
            WHERE h.collegeId = :collegeId
              AND h.action = com.looptask.college.CollegeVerificationAction.REVOKED
            """)
    long countRevokedStudentsByCollegeId(@Param("collegeId") Long collegeId);

    @EntityGraph(attributePaths = "user")
    @Query("""
            SELECT sp FROM StudentProfile sp
            WHERE sp.user.collegeId = :collegeId
              AND (LOWER(sp.fullName) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(sp.user.email) LIKE LOWER(CONCAT('%', :q, '%')))
              AND (:status IS NULL OR sp.collegeVerificationStatus = :status)
              AND (:method IS NULL OR sp.verificationMethod = :method)
            ORDER BY sp.createdAt DESC
            """)
    Page<StudentProfile> searchCollegeStudents(
            @Param("collegeId") Long collegeId,
            @Param("q") String query,
            @Param("status") CollegeVerificationStatus status,
            @Param("method") VerificationMethod method,
            Pageable pageable
    );
}
