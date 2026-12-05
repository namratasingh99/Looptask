package com.looptask.account;

import com.looptask.account.dto.AdminDeletionRequestResponse;
import com.looptask.config.SecurityConfig;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({StudentAccountController.class, CollegeAdminAccountController.class, SuperAdminDeletionController.class})
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        InMemoryRateLimiter.class
})
class AccountDeletionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountDeletionService accountDeletionService;

    private Authentication auth(Long userId, Role role, Long collegeId) {
        User u = new User("u" + userId + "@glbitm.ac.in", "hash", role, collegeId);
        ReflectionTestUtils.setField(u, "id", userId);
        ReflectionTestUtils.setField(u, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(u, "emailVerified", true);
        CustomUserDetails details = new CustomUserDetails(u);
        return new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
    }

    @Test
    void studentCanDeleteOwnAccountWithValidConfirmationAndCsrf() throws Exception {
        mockMvc.perform(post("/api/v1/student/account/delete")
                        .with(authentication(auth(10L, Role.STUDENT, 1L)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"StrongPass@123\",\"confirmDeletion\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/api/v1/student/account/delete")
                        .with(authentication(auth(10L, Role.STUDENT, 1L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"StrongPass@123\",\"confirmDeletion\":true}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void nonSuperAdminsBlockedFromApprovingAdminDeletionRequestsAndSuperAdminCannotSelfDelete() throws Exception {
        mockMvc.perform(post("/api/v1/admin/deletion-requests/5/approve")
                        .with(authentication(auth(10L, Role.STUDENT, 1L)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"try\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/admin/deletion-requests/5/approve")
                        .with(authentication(auth(30L, Role.COLLEGE_ADMIN, 1L)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"try\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/college-admin/account/deletion-request")
                        .with(authentication(auth(1L, Role.SUPER_ADMIN, null)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"StrongPass@123\",\"confirmRequest\":true}"))
                .andExpect(status().isForbidden());

        AdminDeletionRequestResponse approved = new AdminDeletionRequestResponse(
                5L, 30L, "Deleted College Admin #30", "deleted-user-30@deleted.looptask.local",
                1L, "G.L. Bajaj", "Leaving", AdminDeletionStatus.APPROVED, 1L, "Approved",
                Instant.now(), Instant.now(), 1L, "DELETED"
        );
        when(accountDeletionService.approveDeletionRequest(eq(5L), eq(1L), any(), any())).thenReturn(approved);

        mockMvc.perform(post("/api/v1/admin/deletion-requests/5/approve")
                        .with(authentication(auth(1L, Role.SUPER_ADMIN, null)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Approved\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
    }
}
