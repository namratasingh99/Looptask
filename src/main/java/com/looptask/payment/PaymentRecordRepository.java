package com.looptask.payment;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaymentRecordRepository extends JpaRepository<PaymentRecord, Long> {

    Optional<PaymentRecord> findByProjectId(Long projectId);

    List<PaymentRecord> findByProjectIdIn(Collection<Long> projectIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT pr FROM PaymentRecord pr WHERE pr.projectId = :projectId")
    Optional<PaymentRecord> findByProjectIdForUpdate(@Param("projectId") Long projectId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT pr FROM PaymentRecord pr WHERE pr.id = :id")
    Optional<PaymentRecord> findByIdForUpdate(@Param("id") Long id);
}
