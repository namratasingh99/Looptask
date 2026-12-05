package com.looptask.messaging;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    Optional<Conversation> findByParticipantLowUserIdAndParticipantHighUserIdAndContextKey(
            Long participantLowUserId,
            Long participantHighUserId,
            String contextKey
    );

    @Query("""
            SELECT c FROM Conversation c
            WHERE c.participantLowUserId = :userId OR c.participantHighUserId = :userId
            ORDER BY COALESCE(c.lastMessageAt, c.createdAt) DESC
            """)
    List<Conversation> findByParticipant(@Param("userId") Long userId);
}
