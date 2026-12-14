package com.simplify.repository;

import com.simplify.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Integer> {

    @Query("""
            SELECT prt FROM PasswordResetToken prt JOIN FETCH prt.user
            WHERE prt.tokenHash = :tokenHash
              AND prt.usedAt IS NULL
              AND prt.expiresAt > :now
            """)
    Optional<PasswordResetToken> findValidByTokenHash(String tokenHash, Instant now);

    @Modifying
    @Query("DELETE FROM PasswordResetToken prt WHERE prt.user.userId = :userId")
    void deleteByUserId(Integer userId);
}
