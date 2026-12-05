package com.looptask.notification;

import com.looptask.common.PageResponse;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.notification.dto.NotificationResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Persists and queries in-app notifications strictly scoped to their recipient.
 */
@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public void notify(
            Long recipientUserId,
            NotificationType type,
            String title,
            String message,
            String linkUrl
    ) {
        if (recipientUserId == null) {
            return;
        }
        String safeTitle = title != null && title.length() > 160 ? title.substring(0, 160) : title;
        String safeMessage = message != null && message.length() > 500 ? message.substring(0, 500) : message;
        notificationRepository.save(new Notification(recipientUserId, type, safeTitle, safeMessage, linkUrl));
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> listMyNotifications(
            Long recipientUserId,
            boolean unreadOnly,
            int page,
            int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50));
        Page<Notification> notifPage = unreadOnly
                ? notificationRepository.findByRecipientUserIdAndReadFalseOrderByCreatedAtDesc(recipientUserId, pageable)
                : notificationRepository.findByRecipientUserIdOrderByCreatedAtDesc(recipientUserId, pageable);
        return PageResponse.from(notifPage.map(NotificationResponse::from));
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(Long recipientUserId) {
        return notificationRepository.countByRecipientUserIdAndReadFalse(recipientUserId);
    }

    @Transactional
    public NotificationResponse markRead(Long notificationId, Long recipientUserId) {
        Notification notification = notificationRepository.findByIdAndRecipientUserId(notificationId, recipientUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found."));
        notification.markRead(Instant.now());
        return NotificationResponse.from(notificationRepository.save(notification));
    }

    @Transactional
    public int markAllRead(Long recipientUserId) {
        return notificationRepository.markAllRead(recipientUserId, Instant.now());
    }
}
