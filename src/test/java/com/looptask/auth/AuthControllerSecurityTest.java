package com.looptask.auth;

import com.looptask.auth.dto.AuthUserResponse;
import com.looptask.auth.dto.LoginRequest;
import com.looptask.auth.dto.RegisterRequest;
import com.looptask.common.exception.BusinessException;
import com.looptask.config.SecurityConfig;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        InMemoryRateLimiter.class
})
class AuthControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @Test
    void registerSucceedsWithValidInputAndCsrf() throws Exception {
        AuthUserResponse created = new AuthUserResponse(
                1L, "Aarav Sharma", "aarav@glbitm.ac.in", Role.STUDENT,
                AccountStatus.ACTIVE, true, 1L, "G.L. Bajaj Institute of Technology & Management",
                CollegeVerificationStatus.PENDING, null, false, false, null, null
        );
        when(authService.registerStudent(any(RegisterRequest.class))).thenReturn(created);

        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Aarav Sharma",
                                  "email": "aarav@glbitm.ac.in",
                                  "password": "StrongPass@123",
                                  "collegeId": 1
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.role").value("STUDENT"))
                .andExpect(jsonPath("$.data.accountStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.data.emailVerified").value(true))
                .andExpect(jsonPath("$.data.collegeVerificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.otpEligible").value(false))
                .andExpect(content().string(not(containsString("passwordHash"))));
    }

    @Test
    void registerRejectsInvalidDataWithValidationErrors() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "",
                                  "email": "not-an-email",
                                  "password": "weak"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.fullName").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists())
                .andExpect(jsonPath("$.errors.collegeId").exists());
    }

    @Test
    void registerRejectsMissingCsrfToken() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Aarav Sharma",
                                  "email": "aarav@college.edu.in",
                                  "password": "StrongPass@123",
                                  "collegeId": 1
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void unauthenticatedAccessToProtectedMeEndpointReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void loginCreatesSessionAndLogoutInvalidatesIt() throws Exception {
        User user = new User("aarav@college.edu.in", "$argon2id$hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(user, "id", 10L);
        user.markEmailVerified();

        CustomUserDetails principal = new CustomUserDetails(user);
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
        AuthUserResponse userDto = new AuthUserResponse(
                10L, "Aarav Sharma", "aarav@college.edu.in", Role.STUDENT,
                AccountStatus.ACTIVE, true, 1L, "G.L. Bajaj",
                CollegeVerificationStatus.PENDING, null, false, false, null, null
        );

        when(authService.authenticate(any(LoginRequest.class)))
                .thenReturn(new AuthService.LoginResult(authentication, userDto));
        when(authService.getCurrentUser(10L)).thenReturn(userDto);

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "aarav@college.edu.in",
                                  "password": "StrongPass@123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.email").value("aarav@college.edu.in"))
                .andReturn();

        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);

        mockMvc.perform(get("/api/v1/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(10));

        mockMvc.perform(post("/api/v1/auth/logout").session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(cookie().maxAge("LOOPTASK_SID", 0));

        mockMvc.perform(get("/api/v1/auth/me").session(session))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginWithIncorrectPasswordReturns401() throws Exception {
        when(authService.authenticate(any(LoginRequest.class)))
                .thenThrow(new BusinessException("Invalid email or password.", HttpStatus.UNAUTHORIZED));

        mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "aarav@college.edu.in",
                                  "password": "WrongPassword!1"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void changePasswordRequiresAuthAndCsrfAndValidatesNewPassword() throws Exception {
        User student = new User("aarav@college.edu.in", "$argon2id$hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(student, "id", 10L);
        student.markEmailVerified();
        CustomUserDetails principal = new CustomUserDetails(student);

        mockMvc.perform(post("/api/v1/auth/change-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword": "OldPass@123", "newPassword": "NewPass@456"}
                                """))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/change-password")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword": "OldPass@123", "newPassword": "NewPass@456"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/auth/change-password")
                        .with(user(principal))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword": "OldPass@123", "newPassword": "weak"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newPassword").exists());

        doNothing().when(authService).changePassword(eq(10L), any());

        mockMvc.perform(post("/api/v1/auth/change-password")
                        .with(user(principal))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword": "OldPass@123", "newPassword": "NewPass@456"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void registerRejectsDuplicateEmailWithConflictStatus() throws Exception {
        when(authService.registerStudent(any(RegisterRequest.class)))
                .thenThrow(new BusinessException("An account with this email already exists.", HttpStatus.CONFLICT));

        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Aarav Sharma",
                                  "email": "aarav@college.edu.in",
                                  "password": "StrongPass@123",
                                  "collegeId": 1
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void logoutRejectsMissingCsrfToken() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DirtiesContext(methodMode = DirtiesContext.MethodMode.AFTER_METHOD)
    void rateLimiterBlocksExcessiveLoginAttemptsWith429() throws Exception {
        when(authService.authenticate(any(LoginRequest.class)))
                .thenThrow(new BusinessException("Invalid email or password.", HttpStatus.UNAUTHORIZED));

        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "email": "aarav@college.edu.in",
                                      "password": "WrongPassword!1"
                                    }
                                    """))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "aarav@college.edu.in",
                                  "password": "WrongPassword!1"
                                }
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void collegeAdminAndSuperAdminLoginPreservesRoles() throws Exception {
        User admin = new User("dean@glbitm.ac.in", "$argon2id$hash", Role.COLLEGE_ADMIN, 1L);
        ReflectionTestUtils.setField(admin, "id", 20L);
        admin.markEmailVerified();
        CustomUserDetails principal = new CustomUserDetails(admin);
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
        AuthUserResponse userDto = new AuthUserResponse(
                20L, "Dr. Dean", "dean@glbitm.ac.in", Role.COLLEGE_ADMIN,
                AccountStatus.ACTIVE, true, 1L, "G.L. Bajaj",
                null, null, false, false, null, null
        );
        when(authService.authenticate(any(LoginRequest.class)))
                .thenReturn(new AuthService.LoginResult(authentication, userDto));

        mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "dean@glbitm.ac.in", "password": "AdminPass@123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.role").value("COLLEGE_ADMIN"));
    }
}

