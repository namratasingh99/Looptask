package com.looptask.college;

import com.looptask.audit.AuditService;
import com.looptask.college.dto.CollegeResponse;
import com.looptask.college.dto.CollegeStatsResponse;
import com.looptask.college.dto.StudentVerificationItem;
import com.looptask.common.PageResponse;
import com.looptask.config.SecurityConfig;
import com.looptask.security.CustomUserDetails;
import com.looptask.security.InMemoryRateLimiter;
import com.looptask.security.RestAccessDeniedHandler;
import com.looptask.security.RestAuthenticationEntryPoint;
import com.looptask.student.CollegeVerificationStatus;
import com.looptask.student.VerificationMethod;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({
        CollegeController.class,
        SuperAdminCollegeController.class,
        CollegeAdminController.class,
        StudentCollegeVerificationController.class
})
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        InMemoryRateLimiter.class
})
class CollegeAdminAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CollegeService collegeService;

    @MockitoBean
    private CollegeVerificationService collegeVerificationService;

    @MockitoBean
    private AuditService auditService;

    @Test
    void publicActiveCollegesEndpointIsAccessibleWithoutAuthentication() throws Exception {
        when(collegeService.listActiveColleges()).thenReturn(List.of(
                new CollegeResponse(1L, "G.L. Bajaj Institute of Technology & Management", "GLBITM",
                        "glbitm.ac.in", "Greater Noida", "Uttar Pradesh", CollegeStatus.ACTIVE, Instant.now())
        ));

        mockMvc.perform(get("/api/v1/colleges"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].code").value("GLBITM"))
                .andExpect(jsonPath("$.data[0].emailDomain").value("glbitm.ac.in"));
    }

    @Test
    void unauthenticatedRequestsToProtectedEndpointsReturn401() throws Exception {
        mockMvc.perform(get("/api/v1/admin/colleges"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/college-admin/students"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/student/college-verification/request")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"collegeId": 2}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void studentCannotAccessSuperAdminOrCollegeAdminEndpoints() throws Exception {
        CustomUserDetails student = principal(5L, "s@glbitm.ac.in", Role.STUDENT, 1L);

        mockMvc.perform(get("/api/v1/admin/colleges").with(user(student)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/college-admin/students").with(user(student)))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentCanRequestManualCollegeVerificationWhileNonStudentIsForbidden() throws Exception {
        CustomUserDetails student = principal(5L, "s@glbitm.ac.in", Role.STUDENT, 1L);
        CustomUserDetails collegeAdmin = principal(10L, "admin@glbitm.ac.in", Role.COLLEGE_ADMIN, 1L);

        when(collegeVerificationService.requestCollegeVerification(eq(5L), eq(2L), any()))
                .thenReturn(new StudentVerificationItem(
                        5L, "Student", "s@glbitm.ac.in", 2L, "Other Institute", true, AccountStatus.ACTIVE,
                        CollegeVerificationStatus.PENDING, null,
                        false, null, null, null, null, Instant.now()
                ));

        mockMvc.perform(post("/api/v1/student/college-verification/request")
                        .with(user(student))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"collegeId": 2}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.collegeVerificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.collegeId").value(2));

        mockMvc.perform(post("/api/v1/student/college-verification/request")
                        .with(user(collegeAdmin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"collegeId": 2}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void collegeAdminCannotAccessSuperAdminEndpoints() throws Exception {
        CustomUserDetails collegeAdmin = principal(10L, "admin@glbitm.ac.in", Role.COLLEGE_ADMIN, 1L);

        mockMvc.perform(post("/api/v1/admin/college-admins/invite")
                        .with(user(collegeAdmin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Other Admin",
                                  "email": "other@glbitm.ac.in",
                                  "collegeId": 1
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void collegeAdminListsStudentsWithFilterStrictlyForOwnCollegeId() throws Exception {
        CustomUserDetails collegeAdmin = principal(10L, "admin@glbitm.ac.in", Role.COLLEGE_ADMIN, 7L);
        when(collegeService.listCollegeStudents(eq(7L), eq(CollegeStudentFilter.AUTO_VERIFIED), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, false));

        mockMvc.perform(get("/api/v1/college-admin/students?filter=AUTO_VERIFIED").with(user(collegeAdmin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void superAdminCanConfigureEmailDomainAndViewStats() throws Exception {
        CustomUserDetails superAdmin = principal(1L, "owner@looptask.in", Role.SUPER_ADMIN, null);
        when(collegeService.updateCollegeEmailDomain(eq(1L), eq("glbitm.ac.in"), eq(superAdmin), any()))
                .thenReturn(new CollegeResponse(1L, "G.L. Bajaj", "GLBITM", "glbitm.ac.in",
                        "Greater Noida", "Uttar Pradesh", CollegeStatus.ACTIVE, Instant.now()));
        when(collegeService.listCollegeStatistics()).thenReturn(List.of(
                new CollegeStatsResponse(1L, "G.L. Bajaj", "GLBITM", "glbitm.ac.in",
                        CollegeStatus.ACTIVE, 10, 6, 2, 1, 1, 0)
        ));

        mockMvc.perform(patch("/api/v1/admin/colleges/1/email-domain")
                        .with(user(superAdmin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"emailDomain": "glbitm.ac.in"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.emailDomain").value("glbitm.ac.in"));

        mockMvc.perform(get("/api/v1/admin/colleges/stats").with(user(superAdmin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].autoVerifiedCount").value(6));
    }

    private CustomUserDetails principal(Long id, String email, Role role, Long collegeId) {
        User u = new User(email, "hash", role, collegeId);
        ReflectionTestUtils.setField(u, "id", id);
        u.markEmailVerified();
        return new CustomUserDetails(u);
    }
}
