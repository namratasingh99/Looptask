package com.looptask.college;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface CollegeEmailOtpRepository extends JpaRepository<CollegeEmailOtp, Long> {

    Optional<CollegeEmailOtp> findTopByUserIdAndCollegeIdOrderByCreatedAtDesc(Long userId, Long collegeId);

    @Modifying
    @Query("""
            UPDATE CollegeEmailOtp o
            SET o.invalidatedAt = :now
            WHERE o.userId = :userId
              AND o.consumedAt IS NULL
              AND o.invalidatedAt IS NULL
            """)
    int invalidateAllActiveForUser(@Param("userId") Long userId, @Param("now") Instant now);

    @Modifying
    @Query("DELETE FROM CollegeEmailOtp o WHERE o.userId = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}

