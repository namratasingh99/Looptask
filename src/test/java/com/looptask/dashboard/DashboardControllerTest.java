package com.looptask.dashboard;

import com.looptask.config.SecurityConfig;
import com.looptask.dashboard.dto.CollegeAdminOverviewResponse;
import com.looptask.dashboard.dto.StudentDashboardResponse;
import com.looptask.dashboard.dto.SuperAdminOverviewResponse;
import com.looptask.security.CustomUserDetails;
import com.looptask.security.InMemoryRateLimiter;
import com.looptask.security.RestAccessDeniedHandler;
import com.looptask.security.RestAuthenticationEntryPoint;
import com.looptask.student.CollegeVerificationStatus;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DashboardController.class)
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        InMemoryRateLimiter.class
})
class DashboardControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DashboardService dashboardService;

    private Authentication auth(Long userId, Role role, Long collegeId) {
        User user = new User("u" + userId + "@glbitm.ac.in", "hash", role, collegeId);
        ReflectionTestUtils.setField(user, "id", userId);
        ReflectionTestUtils.setField(user, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "emailVerified", true);
        CustomUserDetails details = new CustomUserDetails(user);
        return new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
    }

    @Test
    void studentDashboardRequiresStudentRoleAndReturnsLiveCounts() throws Exception {
        StudentDashboardResponse resp = new StudentDashboardResponse(
                10L, "Aarav Sharma", 1L, "G.L. Bajaj", CollegeVerificationStatus.VERIFIED,
                90, 2, 1, 3, 1, 1, 2, 4, 2, 4.8, 3, List.of(), List.of()
        );
        when(dashboardService.getStudentDashboard(any())).thenReturn(resp);

        mockMvc.perform(get("/api/v1/student/dashboard")
                        .with(authentication(auth(10L, Role.STUDENT, 1L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Aarav Sharma"))
                .andExpect(jsonPath("$.data.activeProjectsCount").value(1))
                .andExpect(jsonPath("$.data.unreadNotificationsCount").value(4));

        mockMvc.perform(get("/api/v1/student/dashboard")
                        .with(authentication(auth(2L, Role.COLLEGE_ADMIN, 1L))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminOverviewsEnforceRoleSeparation() throws Exception {
        when(dashboardService.getCollegeAdminOverview(1L)).thenReturn(
                new CollegeAdminOverviewResponse(1L, "G.L. Bajaj", 12, 10, 2, 0, 0, 4, 3, 2, 1)
        );
        when(dashboardService.getSuperAdminOverview()).thenReturn(
                new SuperAdminOverviewResponse(3, 2, 1, 20, 15, 5, 10, 6, 4, 2, 5)
        );

        mockMvc.perform(get("/api/v1/college-admin/overview")
                        .with(authentication(auth(2L, Role.COLLEGE_ADMIN, 1L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalTasks").value(4));

        mockMvc.perform(get("/api/v1/admin/overview")
                        .with(authentication(auth(2L, Role.COLLEGE_ADMIN, 1L))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/overview")
                        .with(authentication(auth(1L, Role.SUPER_ADMIN, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalColleges").value(3));
    }
}
