package com.looptask.messaging;

import com.looptask.common.PageResponse;
import com.looptask.config.SecurityConfig;
import com.looptask.messaging.dto.ConversationResponse;
import com.looptask.messaging.dto.MessageResponse;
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
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MessagingController.class)
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        InMemoryRateLimiter.class
})
class MessagingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MessagingService messagingService;

    private Authentication auth(Long userId) {
        User user = new User("u" + userId + "@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(user, "id", userId);
        ReflectionTestUtils.setField(user, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "emailVerified", true);
        CustomUserDetails details = new CustomUserDetails(user);
        return new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
    }

    @Test
    void studentCanStartThreadAndSendMessages() throws Exception {
        ConversationResponse conv = new ConversationResponse(
                1L, 20L, "Priya", "G.L. Bajaj", 50L, "API Task", null, null, "Hello", Instant.now(), 0, Instant.now()
        );
        MessageResponse msg = new MessageResponse(
                10L, 1L, 10L, "Aarav", true, "Hello there!", false, Instant.now()
        );
        when(messagingService.startOrGetConversation(eq(10L), any())).thenReturn(conv);
        when(messagingService.getConversationMessages(1L, 10L, 0, 50))
                .thenReturn(new PageResponse<>(List.of(msg), 0, 50, 1, 1, false));
        when(messagingService.sendMessage(eq(1L), eq(10L), any())).thenReturn(msg);

        mockMvc.perform(post("/api/v1/conversations")
                        .with(authentication(auth(10L)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recipientUserId\": 20, \"taskId\": 50}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(1));

        mockMvc.perform(get("/api/v1/conversations/1/messages")
                        .with(authentication(auth(10L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].content").value("Hello there!"));
    }
}
