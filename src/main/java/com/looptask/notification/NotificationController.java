package com.looptask.notification;

import com.looptask.common.ApiResponse;
import com.looptask.common.PageResponse;
import com.looptask.notification.dto.NotificationResponse;
import com.looptask.notification.dto.UnreadCountResponse;
import com.looptask.security.CustomUserDetails;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints for reading and acknowledging the signed-in user's in-app notifications.
 */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<NotificationResponse>>> listNotifications(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Notifications fetched.",
                notificationService.listMyNotifications(principal.getUserId(), unreadOnly, page, size)
        ));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<UnreadCountResponse>> getUnreadCount(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Unread notification count fetched.",
                new UnreadCountResponse(notificationService.getUnreadCount(principal.getUserId()))
        ));
    }

    @PostMapping("/{notificationId}/read")
    public ResponseEntity<ApiResponse<NotificationResponse>> markRead(
            @PathVariable Long notificationId,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Notification marked as read.",
                notificationService.markRead(notificationId, principal.getUserId())
        ));
    }

    @PostMapping("/read-all")
    public ResponseEntity<ApiResponse<UnreadCountResponse>> markAllRead(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        notificationService.markAllRead(principal.getUserId());
        return ResponseEntity.ok(ApiResponse.ok(
                "All notifications marked as read.",
                new UnreadCountResponse(0)
        ));
    }
}
