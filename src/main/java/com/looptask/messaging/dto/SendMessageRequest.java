package com.looptask.messaging.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request to send a message inside an existing conversation.
 */
public record SendMessageRequest(
        @NotBlank(message = "Message content cannot be blank.")
        @Size(min = 1, max = 2000, message = "Message must be between 1 and 2000 characters.")
        String content
) {
}
