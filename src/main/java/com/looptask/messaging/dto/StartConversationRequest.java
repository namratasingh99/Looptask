package com.looptask.messaging.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request to start or open a private conversation with another student.
 */
public record StartConversationRequest(
        @NotNull(message = "Recipient user ID is required.")
        Long recipientUserId,

        Long taskId,

        Long projectId,

        @Size(max = 2000, message = "Initial message must not exceed 2000 characters.")
        String initialMessage
) {
}
