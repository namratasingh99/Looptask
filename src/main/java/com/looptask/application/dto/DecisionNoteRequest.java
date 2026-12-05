package com.looptask.application.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional creator feedback recorded when accepting or rejecting an application.
 */
public record DecisionNoteRequest(
        @Size(max = 500, message = "Decision note must not exceed 500 characters.")
        String decisionNote
) {
}
