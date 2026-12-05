package com.looptask.messaging;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface MessageRepository extends JpaRepository<Message, Long> {

    Page<Message> findByConversationIdOrderByCreatedAtDesc(Long conversationId, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Message m
            SET m.read = true, m.readAt = :readAt
            WHERE m.conversationId = :conversationId
              AND m.senderUserId <> :viewerUserId
              AND m.read = false
            """)
    int markIncomingRead(
            @Param("conversationId") Long conversationId,
            @Param("viewerUserId") Long viewerUserId,
            @Param("readAt") Instant readAt
    );

    @Query("""
            SELECT COUNT(m) FROM Message m
            JOIN Conversation c ON c.id = m.conversationId
            WHERE (c.participantLowUserId = :userId OR c.participantHighUserId = :userId)
              AND m.senderUserId <> :userId
              AND m.read = false
            """)
    long countTotalUnreadForUser(@Param("userId") Long userId);

    @Query("""
            SELECT m.conversationId, COUNT(m) FROM Message m
            WHERE m.conversationId IN :conversationIds
              AND m.senderUserId <> :userId
              AND m.read = false
            GROUP BY m.conversationId
            """)
    List<Object[]> countUnreadPerConversation(
            @Param("conversationIds") Collection<Long> conversationIds,
            @Param("userId") Long userId
    );
}
