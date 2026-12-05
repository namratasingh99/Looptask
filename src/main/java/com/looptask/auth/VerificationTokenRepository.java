package com.looptask.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface VerificationTokenRepository extends JpaRepository<VerificationToken, Long> {

    Optional<VerificationToken> findByTokenHashAndTokenType(String tokenHash, TokenType tokenType);

    Optional<VerificationToken> findTopByUserIdAndTokenTypeOrderByCreatedAtDesc(Long userId, TokenType tokenType);

    @Modifying
    @Query("DELETE FROM VerificationToken vt WHERE vt.user.id = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);

    @Modifying
    @Query("""
            UPDATE VerificationToken vt
            SET vt.usedAt = :now
            WHERE vt.user.id = :userId
              AND vt.tokenType = :tokenType
              AND vt.usedAt IS NULL
            """)
    int invalidateUnusedTokens(
            @Param("userId") Long userId,
            @Param("tokenType") TokenType tokenType,
            @Param("now") Instant now
    );

    @Modifying
    @Query("""
            UPDATE VerificationToken vt
            SET vt.usedAt = :now
            WHERE LOWER(vt.targetEmail) = LOWER(:targetEmail)
              AND vt.tokenType = :tokenType
              AND vt.usedAt IS NULL
            """)
    int invalidateUnusedInvites(
            @Param("targetEmail") String targetEmail,
            @Param("tokenType") TokenType tokenType,
            @Param("now") Instant now
    );
}
