package com.looptask.college;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CollegeRepository extends JpaRepository<College, Long> {

    boolean existsByNameIgnoreCase(String name);

    boolean existsByCodeIgnoreCase(String code);

    List<College> findByStatusOrderByNameAsc(CollegeStatus status);

    Page<College> findByStatusOrderByCreatedAtDesc(CollegeStatus status, Pageable pageable);

    Page<College> findAllByOrderByCreatedAtDesc(Pageable pageable);

    long countByStatus(CollegeStatus status);
}

