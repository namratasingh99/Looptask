package com.looptask.project;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProjectProgressHistoryRepository extends JpaRepository<ProjectProgressHistory, Long> {

    List<ProjectProgressHistory> findByProjectIdOrderByApprovedAtDesc(Long projectId);
}
