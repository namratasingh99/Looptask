package com.looptask.application.dto;

import com.looptask.project.dto.ProjectResponse;

/**
 * Combined payload returned when accepting an application atomically creates a project.
 */
public record AcceptApplicationResponse(
        ApplicationResponse application,
        ProjectResponse project
) {
}
