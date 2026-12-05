package com.looptask.dashboard.dto;

/**
 * College-scoped marketplace and verification metrics shown to a College Admin.
 */
public record CollegeAdminOverviewResponse(
        Long collegeId,
        String collegeName,
        long totalStudents,
        long verifiedStudents,
        long pendingStudents,
        long rejectedStudents,
        long revokedStudents,
        long totalTasks,
        long openTasks,
        long totalProjects,
        long completedProjects
) {
}
