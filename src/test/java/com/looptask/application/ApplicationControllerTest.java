package com.looptask.application;

import com.looptask.application.dto.AcceptApplicationResponse;
import com.looptask.application.dto.ApplicationResponse;
import com.looptask.common.exception.BusinessException;
import com.looptask.config.SecurityConfig;
import com.looptask.project.ProjectStatus;
import com.looptask.project.dto.ProjectResponse;
import com.looptask.security.CustomUserDetails;
import com.looptask.security.InMemoryRateLimiter;
import com.looptask.security.RestAccessDeniedHandler;
import com.looptask.security.RestAuthenticationEntryPoint;
import com.looptask.task.TaskStatus;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ApplicationController.class)
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        InMemoryRateLimiter.class
})
class ApplicationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ApplicationService applicationService;

    private Authentication auth(Long userId, Role role) {
        User user = new User("u" + userId + "@glbitm.ac.in", "hash", role, 1L);
        ReflectionTestUtils.setField(user, "id", userId);
        ReflectionTestUtils.setField(user, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "emailVerified", true);
        CustomUserDetails details = new CustomUserDetails(user);
        return new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
    }

    @Test
    void studentCanApplyAndAcceptApplication() throws Exception {
        ApplicationResponse app = new ApplicationResponse(
                9L, 50L, "Build API", TaskStatus.OPEN, 20L, "Priya", "G.L. Bajaj",
                new BigDecimal("2500"), 5, "Experienced Spring Boot dev.", null,
                ApplicationStatus.PENDING, null, null, Instant.now()
        );
        when(applicationService.applyToTask(eq(50L), eq(20L), any())).thenReturn(app);

        mockMvc.perform(post("/api/v1/tasks/50/applications")
                        .with(authentication(auth(20L, Role.STUDENT)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "proposedAmount": 2500,
                                  "estimatedDays": 5,
                                  "coverLetter": "Experienced Spring Boot developer ready to deliver."
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(9));

        ProjectResponse project = new ProjectResponse(
                100L, 50L, 9L, 10L, "Aarav", 20L, "Priya", 1L, "G.L. Bajaj",
                "Build API", new BigDecimal("2500"), ProjectStatus.IN_PROGRESS, 0, null,
                null, Instant.now(), null, Instant.now()
        );
        when(applicationService.acceptApplication(eq(9L), eq(10L), any(), any()))
                .thenReturn(new AcceptApplicationResponse(app, project));

        mockMvc.perform(post("/api/v1/applications/9/accept")
                        .with(authentication(auth(10L, Role.STUDENT)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisionNote\": \"Selected\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.project.id").value(100));
    }

    @Test
    void taskCreatorDirectApiApplyRequestIsRejectedWithForbidden() throws Exception {
        when(applicationService.applyToTask(eq(50L), eq(10L), any()))
                .thenThrow(new BusinessException("You cannot apply to your own task.", HttpStatus.FORBIDDEN));

        mockMvc.perform(post("/api/v1/tasks/50/applications")
                        .with(authentication(auth(10L, Role.STUDENT)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "proposedAmount": 500,
                                  "estimatedDays": 3,
                                  "coverLetter": "Attempting to apply to my own posted task."
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("You cannot apply to your own task."));
    }
}
