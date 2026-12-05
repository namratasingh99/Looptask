package com.looptask.college.dto;

import com.looptask.college.College;
import com.looptask.college.CollegeStatus;

import java.time.Instant;

/**
 * Public and administrative view of a college record.
 */
public record CollegeResponse(
        Long id,
        String name,
        String code,
        String emailDomain,
        String city,
        String state,
        CollegeStatus status,
        Instant createdAt
) {
    public static CollegeResponse from(College college) {
        return new CollegeResponse(
                college.getId(),
                college.getName(),
                college.getCode(),
                college.getEmailDomain(),
                college.getCity(),
                college.getState(),
                college.getStatus(),
                college.getCreatedAt()
        );
    }
}

