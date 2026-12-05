package com.looptask.skill;

import com.looptask.config.SecurityConfig;
import com.looptask.security.CustomUserDetails;
import com.looptask.security.InMemoryRateLimiter;
import com.looptask.security.RestAccessDeniedHandler;
import com.looptask.security.RestAuthenticationEntryPoint;
import com.looptask.skill.dto.SkillCatalogResponse;
import com.looptask.skill.dto.StudentSkillResponse;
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

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SkillController.class)
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        InMemoryRateLimiter.class
})
class SkillControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SkillService skillService;

    private Authentication auth(Long userId, Role role) {
        User user = new User("u" + userId + "@glbitm.ac.in", "hash", role, 1L);
        ReflectionTestUtils.setField(user, "id", userId);
        ReflectionTestUtils.setField(user, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "emailVerified", true);
        CustomUserDetails details = new CustomUserDetails(user);
        return new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
    }

    @Test
    void authenticatedUserCanSearchSkillsCatalog() throws Exception {
        when(skillService.listCatalog("java")).thenReturn(List.of(
                new SkillCatalogResponse(1L, "Java", "java", "Backend Development")
        ));

        mockMvc.perform(get("/api/v1/skills?q=java")
                        .with(authentication(auth(10L, Role.STUDENT))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("Java"));
    }

    @Test
    void studentCanAddAndRemoveOwnSkill() throws Exception {
        StudentSkillResponse added = new StudentSkillResponse(
                9L, 1L, "Java", "java", "Backend Development", SkillProficiency.ADVANCED, 2
        );
        when(skillService.addStudentSkill(eq(10L), any())).thenReturn(added);

        mockMvc.perform(post("/api/v1/student/skills")
                        .with(authentication(auth(10L, Role.STUDENT)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "skillId": 1,
                                  "proficiency": "ADVANCED",
                                  "yearsExperience": 2
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.skillId").value(1))
                .andExpect(jsonPath("$.data.proficiency").value("ADVANCED"));

        mockMvc.perform(delete("/api/v1/student/skills/1")
                        .with(authentication(auth(10L, Role.STUDENT)))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void adminCannotAccessStudentSkillWriteEndpoint() throws Exception {
        mockMvc.perform(post("/api/v1/student/skills")
                        .with(authentication(auth(2L, Role.COLLEGE_ADMIN)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "skillId": 1,
                                  "proficiency": "BEGINNER"
                                }
                                """))
                .andExpect(status().isForbidden());
    }
}
