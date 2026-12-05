package com.looptask.college.dto;

import java.time.Instant;

/**
 * Direct activation invitation payload returned to Super Admin for sharing without SMTP.
 */
public record CollegeAdminInviteResponse(
        String invitedEmail,
        String collegeName,
        String inviteUrl,
        Instant expiresAt
) {
}
