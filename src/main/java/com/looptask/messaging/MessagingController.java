package com.looptask.messaging;

import com.looptask.common.ApiResponse;
import com.looptask.messaging.dto.ConversationResponse;
import com.looptask.messaging.dto.MessageResponse;
import com.looptask.messaging.dto.SendMessageRequest;
import com.looptask.messaging.dto.StartConversationRequest;
import com.looptask.notification.dto.UnreadCountResponse;
import com.looptask.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.looptask.common.PageResponse;

import java.util.List;

/**
 * Participant-scoped private messaging endpoints for verified students.
 */
@RestController
@RequestMapping("/api/v1/conversations")
@PreAuthorize("hasRole('STUDENT')")
public class MessagingController {

    private final MessagingService messagingService;

    public MessagingController(MessagingService messagingService) {
        this.messagingService = messagingService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ConversationResponse>>> listConversations(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Conversations fetched.",
                messagingService.listMyConversations(principal.getUserId())
        ));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ConversationResponse>> startConversation(
            @Valid @RequestBody StartConversationRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        ConversationResponse conversation = messagingService.startOrGetConversation(principal.getUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Conversation ready.", conversation));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<UnreadCountResponse>> unreadCount(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Unread messages count fetched.",
                new UnreadCountResponse(messagingService.getUnreadMessagesCount(principal.getUserId()))
        ));
    }

    @GetMapping("/{conversationId}/messages")
    public ResponseEntity<ApiResponse<PageResponse<MessageResponse>>> getMessages(
            @PathVariable Long conversationId,
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Messages fetched.",
                messagingService.getConversationMessages(conversationId, principal.getUserId(), page, size)
        ));
    }

    @PostMapping("/{conversationId}/messages")
    public ResponseEntity<ApiResponse<MessageResponse>> sendMessage(
            @PathVariable Long conversationId,
            @Valid @RequestBody SendMessageRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        MessageResponse message = messagingService.sendMessage(conversationId, principal.getUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Message sent.", message));
    }
}
