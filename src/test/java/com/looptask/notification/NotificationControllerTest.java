package com.looptask.notification;

import com.looptask.common.PageResponse;
import com.looptask.config.SecurityConfig;
import com.looptask.notification.dto.NotificationResponse;
import com.looptask.security.CustomUserDetails;
import com.looptask.security.InMemoryRateLimiter;
import com.looptask.security.RestAccessDeniedHandler;
import com.looptask.security.RestAuthenticationEntryPoint;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        InMemoryRateLimiter.class
})
class NotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationService notificationService;

    private Authentication auth(Long userId) {
        User user = new User("u" + userId + "@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(user, "id", userId);
        ReflectionTestUtils.setField(user, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "emailVerified", true);
        CustomUserDetails details = new CustomUserDetails(user);
        return new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
    }

    @Test
    void userCanFetchAndMarkOwnNotificationsRead() throws Exception {
        NotificationResponse notif = new NotificationResponse(
                1L, NotificationType.APPLICATION_RECEIVED, "New application", "Someone applied", "/tasks.html",
                false, null, Instant.now()
        );
        when(notificationService.listMyNotifications(10L, false, 0, 20)).thenReturn(
                new PageResponse<>(List.of(notif), 0, 20, 1, 1, false)
        );
        when(notificationService.getUnreadCount(10L)).thenReturn(1L);
        when(notificationService.markAllRead(10L)).thenReturn(1);

        mockMvc.perform(get("/api/v1/notifications")
                        .with(authentication(auth(10L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].title").value("New application"));

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .with(authentication(auth(10L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1));

        mockMvc.perform(post("/api/v1/notifications/read-all")
                        .with(authentication(auth(10L)))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(0));
    }
}
