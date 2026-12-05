package com.looptask.submission;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface SubmissionFileRepository extends JpaRepository<SubmissionFile, Long> {

    List<SubmissionFile> findBySubmissionIdOrderByIdAsc(Long submissionId);

    List<SubmissionFile> findBySubmissionIdInOrderByIdAsc(Collection<Long> submissionIds);
}
