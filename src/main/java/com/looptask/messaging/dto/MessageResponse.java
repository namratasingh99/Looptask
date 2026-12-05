package com.looptask.messaging.dto;

import com.looptask.messaging.Message;

import java.time.Instant;

/**
 * Chat message returned inside an authorized participant thread.
 */
public record MessageResponse(
        Long id,
        Long conversationId,
        Long senderUserId,
        String senderName,
        boolean mine,
        String content,
        boolean read,
        Instant createdAt
) {
    public static MessageResponse from(Message message, String senderName, Long viewerUserId) {
        return new MessageResponse(
                message.getId(),
                message.getConversationId(),
                message.getSenderUserId(),
                senderName,
                message.getSenderUserId().equals(viewerUserId),
                message.getContent(),
                message.isRead(),
                message.getCreatedAt()
        );
    }
}
