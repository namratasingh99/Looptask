package com.looptask.submission.dto;

import com.looptask.submission.SubmissionFile;

import java.time.Instant;

/**
 * Safe file attachment metadata returned to authorized project participants.
 */
public record SubmissionFileResponse(
        Long id,
        String originalFilename,
        String contentType,
        long fileSize,
        Instant createdAt
) {
    public static SubmissionFileResponse from(SubmissionFile file) {
        return new SubmissionFileResponse(
                file.getId(),
                file.getOriginalFilename(),
                file.getContentType(),
                file.getFileSize(),
                file.getCreatedAt()
        );
    }
}
