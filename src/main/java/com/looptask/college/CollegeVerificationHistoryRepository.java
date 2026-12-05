package com.looptask.college;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CollegeVerificationHistoryRepository extends JpaRepository<CollegeVerificationHistory, Long> {

    List<CollegeVerificationHistory> findByStudentUserIdOrderByCreatedAtDesc(Long studentUserId);

    List<CollegeVerificationHistory> findByStudentUserIdAndCollegeIdOrderByCreatedAtDesc(
            Long studentUserId,
            Long collegeId
    );

    boolean existsByStudentUserIdAndCollegeId(Long studentUserId, Long collegeId);
}

