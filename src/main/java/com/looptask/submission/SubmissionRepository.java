package com.looptask.submission;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {

    List<Submission> findByProjectIdOrderByVersionNumberDesc(Long projectId);

    Optional<Submission> findTopByProjectIdOrderByVersionNumberDesc(Long projectId);

    boolean existsByProjectIdAndStatus(Long projectId, SubmissionStatus status);

    boolean existsByProjectIdAndStatusAndIdNot(Long projectId, SubmissionStatus status, Long id);
}
