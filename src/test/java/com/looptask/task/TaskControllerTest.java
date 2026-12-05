package com.looptask.task;

import com.looptask.config.SecurityConfig;
import com.looptask.security.CustomUserDetails;
import com.looptask.security.InMemoryRateLimiter;
import com.looptask.security.RestAccessDeniedHandler;
import com.looptask.security.RestAuthenticationEntryPoint;
import com.looptask.skill.dto.SkillCatalogResponse;
import com.looptask.task.dto.FeaturedTaskResponse;
import com.looptask.task.dto.TaskResponse;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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

@WebMvcTest(TaskController.class)
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        InMemoryRateLimiter.class
})
class TaskControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TaskService taskService;

    private Authentication auth(Long userId, Role role) {
        User user = new User("u" + userId + "@glbitm.ac.in", "hash", role, 1L);
        ReflectionTestUtils.setField(user, "id", userId);
        ReflectionTestUtils.setField(user, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "emailVerified", true);
        CustomUserDetails details = new CustomUserDetails(user);
        return new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
    }

    @Test
    void verifiedStudentCanPostTaskAndRejectsJavascriptAttachment() throws Exception {
        TaskResponse created = new TaskResponse(
                100L, 10L, "Aarav Sharma", 1L, "G.L. Bajaj",
                "Spring Boot API", "Build clean REST endpoints for event tracker.",
                TaskCategory.DEVELOPMENT, TaskType.FIXED_PRICE,
                new BigDecimal("2000.00"), new BigDecimal("3500.00"), "INR",
                Instant.now().plus(5, ChronoUnit.DAYS),
                TaskVisibility.ALL_COLLEGES, TaskStatus.OPEN, null, 0,
                List.of(), Instant.now(), Instant.now()
        );
        when(taskService.createTask(eq(10L), any(), any())).thenReturn(created);

        mockMvc.perform(post("/api/v1/tasks")
                        .with(authentication(auth(10L, Role.STUDENT)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Spring Boot API",
                                  "description": "Build clean REST endpoints for campus event tracker.",
                                  "category": "DEVELOPMENT",
                                  "taskType": "FIXED_PRICE",
                                  "budgetMin": 2000.00,
                                  "budgetMax": 3500.00,
                                  "visibility": "ALL_COLLEGES"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(100))
                .andExpect(jsonPath("$.data.status").value("OPEN"));

        mockMvc.perform(post("/api/v1/tasks")
                        .with(authentication(auth(10L, Role.STUDENT)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Spring Boot API",
                                  "description": "Build clean REST endpoints for campus event tracker.",
                                  "category": "DEVELOPMENT",
                                  "taskType": "FIXED_PRICE",
                                  "budgetMin": 2000.00,
                                  "attachmentUrl": "javascript:alert(1)"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.attachmentUrl").exists());
    }

    @Test
    void anonymousUserCanFetchFeaturedTasks() throws Exception {
        FeaturedTaskResponse item = new FeaturedTaskResponse(
                42L, "G.L. Bajaj", "React Portfolio", TaskCategory.DEVELOPMENT, TaskType.FIXED_PRICE,
                new BigDecimal("1500.00"), new BigDecimal("2500.00"), "INR",
                Instant.now().plus(4, ChronoUnit.DAYS), 2,
                List.of(new SkillCatalogResponse(1L, "JavaScript", "javascript", "DEVELOPMENT"))
        );
        when(taskService.listFeaturedPublicTasks()).thenReturn(List.of(item));

        mockMvc.perform(get("/api/v1/tasks/featured"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value(42))
                .andExpect(jsonPath("$.data[0].collegeName").value("G.L. Bajaj"));
    }
}
