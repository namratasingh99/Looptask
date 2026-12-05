package com.looptask.messaging.dto;

import java.time.Instant;

/**
 * Thread summary view shown in a student's inbox.
 */
public record ConversationResponse(
        Long id,
        Long otherParticipantUserId,
        String otherParticipantName,
        String otherParticipantCollegeName,
        Long taskId,
        String taskTitle,
        Long projectId,
        String projectTitle,
        String lastMessagePreview,
        Instant lastMessageAt,
        long unreadCount,
        Instant createdAt
) {
}
