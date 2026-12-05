package com.looptask.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.looptask.common.ApiResponse;
import com.looptask.user.AccountStatus;
import com.looptask.user.User;
import com.looptask.user.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Objects;

/**
 * Ensures stateful session principals reflect current database account status and collegeId.
 * Suspended accounts are blocked immediately and re-verified students receive updated college permissions
 * without requiring logout/login.
 */
public class SessionFreshnessFilter extends OncePerRequestFilter {

    private final ObjectProvider<UserRepository> userRepositoryProvider;
    private final SecurityContextRepository securityContextRepository;
    private final ObjectMapper objectMapper;

    public SessionFreshnessFilter(
            ObjectProvider<UserRepository> userRepositoryProvider,
            SecurityContextRepository securityContextRepository,
            ObjectMapper objectMapper
    ) {
        this.userRepositoryProvider = userRepositoryProvider;
        this.securityContextRepository = securityContextRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        UserRepository userRepository = userRepositoryProvider.getIfAvailable();

        if (auth != null && userRepository != null && auth.getPrincipal() instanceof CustomUserDetails principal) {
            User fresh = userRepository.findById(principal.getUserId()).orElse(null);
            if (fresh == null || fresh.getAccountStatus() != AccountStatus.ACTIVE) {
                invalidateSession(request, response);
                HttpStatus status;
                String msg;
                if (fresh != null && fresh.getAccountStatus() == AccountStatus.DELETED) {
                    status = HttpStatus.FORBIDDEN;
                    msg = "This account has been deleted.";
                } else if (fresh != null && fresh.getAccountStatus() == AccountStatus.SUSPENDED) {
                    status = HttpStatus.FORBIDDEN;
                    msg = "Your account has been suspended.";
                } else {
                    status = HttpStatus.UNAUTHORIZED;
                    msg = "Session is no longer valid. Please log in again.";
                }
                response.setStatus(status.value());
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                objectMapper.writeValue(response.getOutputStream(), ApiResponse.error(msg));
                return;
            }

            if (hasPrincipalDrift(principal, fresh)) {
                CustomUserDetails updated = new CustomUserDetails(fresh);
                UsernamePasswordAuthenticationToken updatedAuth = new UsernamePasswordAuthenticationToken(
                        updated,
                        auth.getCredentials(),
                        updated.getAuthorities()
                );
                SecurityContext updatedContext = SecurityContextHolder.createEmptyContext();
                updatedContext.setAuthentication(updatedAuth);
                SecurityContextHolder.setContext(updatedContext);
                securityContextRepository.saveContext(updatedContext, request, response);
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean hasPrincipalDrift(CustomUserDetails cached, User fresh) {
        return !Objects.equals(cached.getCollegeId(), fresh.getCollegeId())
                || cached.getAccountStatus() != fresh.getAccountStatus()
                || cached.getRole() != fresh.getRole()
                || cached.isEmailVerified() != fresh.isEmailVerified();
    }

    private void invalidateSession(HttpServletRequest request, HttpServletResponse response) {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        Cookie clearCookie = new Cookie("LOOPTASK_SID", "");
        clearCookie.setPath("/");
        clearCookie.setMaxAge(0);
        clearCookie.setHttpOnly(true);
        response.addCookie(clearCookie);
    }
}
