package com.looptask.college;

import org.springframework.util.StringUtils;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Exact, case-insensitive domain normalizer and matcher that rejects lookalike or
 * subdomain variations unless explicitly configured as the college's domain.
 */
public final class EmailDomainMatcher {

    private static final Pattern VALID_DOMAIN_PATTERN =
            Pattern.compile("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$");

    private EmailDomainMatcher() {
    }

    public static String normalizeConfiguredDomain(String rawDomain) {
        if (!StringUtils.hasText(rawDomain)) {
            return null;
        }
        String cleaned = rawDomain.trim().toLowerCase(Locale.ROOT);
        if (cleaned.startsWith("@")) {
            cleaned = cleaned.substring(1);
        }
        if (!VALID_DOMAIN_PATTERN.matcher(cleaned).matches()) {
            throw new IllegalArgumentException("Invalid email domain format. Example: glbitm.ac.in");
        }
        return cleaned;
    }

    public static String extractDomain(String email) {
        if (!StringUtils.hasText(email)) {
            return "";
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        int atIndex = normalized.lastIndexOf('@');
        if (atIndex < 0 || atIndex == normalized.length() - 1) {
            return "";
        }
        return normalized.substring(atIndex + 1);
    }

    public static boolean matchesExact(String email, String approvedDomain) {
        if (!StringUtils.hasText(approvedDomain)) {
            return false;
        }
        String emailDomain = extractDomain(email);
        String normalizedApproved = approvedDomain.trim().toLowerCase(Locale.ROOT);
        return !emailDomain.isEmpty() && emailDomain.equals(normalizedApproved);
    }
}

