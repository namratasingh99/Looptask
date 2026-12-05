package com.looptask.dashboard.dto;

import com.looptask.project.dto.ProjectResponse;
import com.looptask.student.CollegeVerificationStatus;
import com.looptask.task.dto.TaskResponse;

import java.util.List;

/**
 * Aggregated workspace summary returned for the signed-in student's main dashboard.
 */
public record StudentDashboardResponse(
        Long userId,
        String fullName,
        Long collegeId,
        String collegeName,
        CollegeVerificationStatus collegeVerificationStatus,
        int profileCompletionPercentage,
        long postedTasksCount,
        long openPostedTasksCount,
        long pendingApplicationsCount,
        long acceptedApplicationsCount,
        long activeProjectsCount,
        long completedProjectsCount,
        long unreadNotificationsCount,
        long unreadMessagesCount,
        double averageRating,
        long reviewCount,
        List<TaskResponse> recentOpenTasks,
        List<ProjectResponse> recentActiveProjects
) {
}
