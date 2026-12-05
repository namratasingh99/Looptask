package com.looptask.dashboard.dto;

/**
 * Platform-wide marketplace and verification overview metrics shown to Super Admin.
 */
public record SuperAdminOverviewResponse(
        long totalColleges,
        long activeColleges,
        long pendingColleges,
        long totalStudents,
        long verifiedStudents,
        long pendingStudents,
        long totalTasks,
        long openTasks,
        long totalProjects,
        long completedProjects,
        long totalReviews
) {
}
