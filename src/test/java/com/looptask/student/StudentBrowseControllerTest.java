package com.looptask.student;

import com.looptask.common.PageResponse;
import com.looptask.config.SecurityConfig;
import com.looptask.security.CustomUserDetails;
import com.looptask.security.InMemoryRateLimiter;
import com.looptask.security.RestAccessDeniedHandler;
import com.looptask.security.RestAuthenticationEntryPoint;
import com.looptask.skill.SkillProficiency;
import com.looptask.student.dto.PublicStudentProfileResponse;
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

import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StudentBrowseController.class)
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        InMemoryRateLimiter.class
})
class StudentBrowseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentBrowseService studentBrowseService;

    private Authentication auth(Long userId) {
        User user = new User("viewer@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(user, "id", userId);
        ReflectionTestUtils.setField(user, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "emailVerified", true);
        CustomUserDetails details = new CustomUserDetails(user);
        return new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
    }

    @Test
    void unauthenticatedUserRejectedFromBrowseStudents() throws Exception {
        mockMvc.perform(get("/api/v1/students"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedStudentCanBrowsePublicStudentsWithFilters() throws Exception {
        PageResponse<PublicStudentProfileResponse> page = new PageResponse<>(
                List.of(new PublicStudentProfileResponse(
                        11L, "Ananya Verma", 1L, "G.L. Bajaj", true,
                        null, "Backend dev", "B.Tech", "CSE", 2026,
                        null, null, null, null, null, null, 70, 4.5, 2, List.of()
                )),
                0, 12, 1, 1, false
        );

        when(studentBrowseService.browsePublicStudents(
                eq("Ananya"), eq(1L), eq(SkillProficiency.EXPERT), eq(1L), eq(true), eq("completion"), eq(0), eq(12)
        )).thenReturn(page);

        mockMvc.perform(get("/api/v1/students?q=Ananya&skillId=1&proficiency=EXPERT&collegeId=1&verifiedOnly=true")
                        .with(authentication(auth(10L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items[0].fullName").value("Ananya Verma"))
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }
}
