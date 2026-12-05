package com.looptask.student;

import com.looptask.config.SecurityConfig;
import com.looptask.security.CustomUserDetails;
import com.looptask.security.InMemoryRateLimiter;
import com.looptask.security.RestAccessDeniedHandler;
import com.looptask.security.RestAuthenticationEntryPoint;
import com.looptask.student.dto.PrivateStudentProfileResponse;
import com.looptask.student.dto.PublicStudentProfileResponse;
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

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StudentProfileController.class)
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        InMemoryRateLimiter.class
})
class StudentProfileControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentProfileService studentProfileService;

    private Authentication auth(Long userId, Role role, Long collegeId) {
        User user = new User("user" + userId + "@glbitm.ac.in", "hash", role, collegeId);
        ReflectionTestUtils.setField(user, "id", userId);
        ReflectionTestUtils.setField(user, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "emailVerified", true);
        CustomUserDetails details = new CustomUserDetails(user);
        return new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
    }

    @Test
    void studentCanFetchOwnPrivateProfile() throws Exception {
        PrivateStudentProfileResponse response = new PrivateStudentProfileResponse(
                10L, "student@glbitm.ac.in", AccountStatus.ACTIVE, true,
                1L, "G.L. Bajaj", CollegeVerificationStatus.VERIFIED,
                VerificationMethod.EMAIL_OTP, "Verified", null,
                "Aarav Sharma", null, "Java dev", "B.Tech", "CSE", 2026,
                "CGPA 8.5", "https://github.com/aarav", null, null,
                "Projects", "Hackathon", true, 80, List.of(), Instant.now()
        );
        when(studentProfileService.getOwnProfile(10L)).thenReturn(response);

        mockMvc.perform(get("/api/v1/student/profile")
                        .with(authentication(auth(10L, Role.STUDENT, 1L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.fullName").value("Aarav Sharma"))
                .andExpect(jsonPath("$.data.completionPercentage").value(80))
                .andExpect(jsonPath("$.data.email").value("student@glbitm.ac.in"));
    }

    @Test
    void nonStudentRoleBlockedFromStudentProfileManagementEndpoint() throws Exception {
        mockMvc.perform(get("/api/v1/student/profile")
                        .with(authentication(auth(2L, Role.COLLEGE_ADMIN, 1L))))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateProfileRejectsUnsafeJavascriptUrl() throws Exception {
        mockMvc.perform(put("/api/v1/student/profile")
                        .with(authentication(auth(10L, Role.STUDENT, 1L)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Aarav Sharma",
                                  "githubUrl": "javascript:alert(1)"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.githubUrl").exists());
    }

    @Test
    void publicProfileEndpointOmitsSensitivePrivateFields() throws Exception {
        PublicStudentProfileResponse publicProfile = new PublicStudentProfileResponse(
                15L, "Priya Verma", 1L, "G.L. Bajaj", true,
                null, "UI Designer", "B.Tech", "CSE", 2026,
                null, "https://github.com/priya", null, null, null, null, 60, 0.0, 0, List.of()
        );
        when(studentProfileService.getPublicProfile(eq(15L), eq(10L))).thenReturn(publicProfile);

        mockMvc.perform(get("/api/v1/students/15")
                        .with(authentication(auth(10L, Role.STUDENT, 1L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Priya Verma"))
                .andExpect(jsonPath("$.data.collegeVerified").value(true))
                .andExpect(content().string(not(containsString("verificationNote"))))
                .andExpect(content().string(not(containsString("revocationReason"))))
                .andExpect(content().string(not(containsString("accountStatus"))));
    }
}
