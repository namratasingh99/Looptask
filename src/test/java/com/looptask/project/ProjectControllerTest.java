package com.looptask.project;

import com.looptask.common.exception.BusinessException;
import com.looptask.config.SecurityConfig;
import com.looptask.project.dto.ProjectProgressHistoryResponse;
import com.looptask.project.dto.ProjectResponse;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProjectController.class)
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        InMemoryRateLimiter.class
})
class ProjectControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProjectService projectService;

    private Authentication auth(Long userId) {
        User user = new User("u" + userId + "@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(user, "id", userId);
        ReflectionTestUtils.setField(user, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "emailVerified", true);
        CustomUserDetails details = new CustomUserDetails(user);
        return new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
    }

    @Test
    void directProgressPatchIsForbiddenAndCreatorCanCompleteProject() throws Exception {
        when(projectService.updateProgress(eq(5L), eq(20L), any()))
                .thenThrow(new BusinessException("Direct progress override forbidden.", HttpStatus.FORBIDDEN));

        mockMvc.perform(patch("/api/v1/projects/5/progress")
                        .with(authentication(auth(20L)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"progressPercentage\": 90}"))
                .andExpect(status().isForbidden());

        when(projectService.getProgressHistory(5L, 20L)).thenReturn(List.of(
                new ProjectProgressHistoryResponse(1L, 5L, 10L, "Hero done", 10L, "Aarav", 0, 30, "Good", Instant.now())
        ));
        mockMvc.perform(get("/api/v1/projects/5/progress-history")
                        .with(authentication(auth(20L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].newPercentage").value(30));

        ProjectResponse completed = new ProjectResponse(
                5L, 1L, 2L, 10L, "Aarav", 20L, "Priya", 1L, "G.L. Bajaj",
                "Landing Page", new BigDecimal("500.00"), ProjectStatus.COMPLETED, 100, "Done",
                null, Instant.now(), Instant.now(), Instant.now()
        );
        when(projectService.completeProject(eq(5L), eq(10L), any(), any())).thenReturn(completed);
        when(projectService.completeProject(eq(5L), eq(20L), any(), any()))
                .thenThrow(new BusinessException("Only the task creator can complete.", HttpStatus.FORBIDDEN));

        mockMvc.perform(post("/api/v1/projects/5/complete")
                        .with(authentication(auth(20L)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/projects/5/complete")
                        .with(authentication(auth(10L)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"submissionId\": 10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.progressPercentage").value(100));
    }
}
