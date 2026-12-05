package com.looptask.account;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminDeletionRequestRepository extends JpaRepository<AdminDeletionRequest, Long> {

    boolean existsByRequesterUserIdAndStatus(Long requesterUserId, AdminDeletionStatus status);

    Page<AdminDeletionRequest> findAllByOrderByRequestedAtDesc(Pageable pageable);

    Page<AdminDeletionRequest> findByStatusOrderByRequestedAtDesc(AdminDeletionStatus status, Pageable pageable);
}
