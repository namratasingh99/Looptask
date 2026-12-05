package com.looptask.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.looptask.common.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;

/**
 * Applies per-IP rate limits to sensitive authentication endpoints.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Map<String, RateRule> RULES = Map.ofEntries(
            Map.entry("/api/v1/auth/login", new RateRule("login", 10, 60)),
            Map.entry("/api/v1/auth/register", new RateRule("register", 5, 900)),
            Map.entry("/api/v1/auth/change-password", new RateRule("change-pw", 5, 900)),
            Map.entry("/api/v1/auth/accept-college-admin-invite", new RateRule("invite-accept", 5, 900)),
            Map.entry("/api/v1/student/college-verification/request", new RateRule("college-request", 5, 900)),
            Map.entry("/api/v1/student/account/delete", new RateRule("student-delete", 5, 900)),
            Map.entry("/api/v1/college-admin/account/deletion-request", new RateRule("admin-delete-req", 5, 900))
    );

    private final InMemoryRateLimiter rateLimiter;
    private final ObjectMapper objectMapper;

    public RateLimitFilter(InMemoryRateLimiter rateLimiter, ObjectMapper objectMapper) {
        this.rateLimiter = rateLimiter;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!HttpMethod.POST.matches(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        RateRule rule = RULES.get(request.getRequestURI());
        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
        String bucketKey = rule.bucketName + ":" + clientIp;
        InMemoryRateLimiter.RateLimitResult result = rateLimiter.tryConsume(bucketKey, rule.maxRequests, rule.windowSeconds);

        if (!result.allowed()) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", String.valueOf(result.retryAfterSeconds()));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(
                    response.getOutputStream(),
                    ApiResponse.error("Too many requests. Please wait before trying again.")
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    private record RateRule(String bucketName, int maxRequests, long windowSeconds) {
    }
}

