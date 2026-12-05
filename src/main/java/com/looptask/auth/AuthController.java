package com.looptask.auth;

import com.looptask.auth.dto.AcceptCollegeAdminInviteRequest;
import com.looptask.auth.dto.AuthUserResponse;
import com.looptask.auth.dto.ChangePasswordRequest;
import com.looptask.auth.dto.LoginRequest;
import com.looptask.auth.dto.RegisterRequest;
import com.looptask.common.ApiResponse;
import com.looptask.security.CustomUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.CookieClearingLogoutHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for CSRF initialization, student registration, College Admin invite acceptance,
 * session-based login/logout, authenticated password change, and reading the current session.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final String SESSION_COOKIE_NAME = "LOOPTASK_SID";

    private final AuthService authService;
    private final SecurityContextRepository securityContextRepository;
    private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();
    private final CookieClearingLogoutHandler cookieClearingHandler =
            new CookieClearingLogoutHandler(SESSION_COOKIE_NAME);

    public AuthController(AuthService authService, SecurityContextRepository securityContextRepository) {
        this.authService = authService;
        this.securityContextRepository = securityContextRepository;
    }

    @GetMapping("/csrf")
    public ResponseEntity<ApiResponse<Void>> initCsrf(CsrfToken csrfToken) {
        csrfToken.getToken();
        return ResponseEntity.ok(ApiResponse.ok("CSRF token ready."));
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthUserResponse>> register(@Valid @RequestBody RegisterRequest request) {
        AuthUserResponse created = authService.registerStudent(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Registration successful. You can now sign in.", created));
    }

    @PostMapping("/accept-college-admin-invite")
    public ResponseEntity<ApiResponse<AuthUserResponse>> acceptCollegeAdminInvite(
            @Valid @RequestBody AcceptCollegeAdminInviteRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthUserResponse created = authService.acceptCollegeAdminInvite(request, httpRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("College Admin account activated. You can now log in.", created));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthUserResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        AuthService.LoginResult result = authService.authenticate(request);

        httpRequest.getSession(true);
        httpRequest.changeSessionId();

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(result.authentication());
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, httpRequest, httpResponse);

        return ResponseEntity.ok(ApiResponse.ok("Login successful.", result.user()));
    }

    @PostMapping("/change-password")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        authService.changePassword(principal.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Password updated successfully."));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication
    ) {
        logoutHandler.logout(request, response, authentication);
        cookieClearingHandler.logout(request, response, authentication);
        return ResponseEntity.ok(ApiResponse.ok("Logged out successfully."));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<AuthUserResponse>> currentUser(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        AuthUserResponse user = authService.getCurrentUser(principal.getUserId());
        return ResponseEntity.ok(ApiResponse.ok("Authenticated user fetched.", user));
    }
}
