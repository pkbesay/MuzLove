package com.muzlove.backend;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;

public interface AuthSessionRepository
        extends JpaRepository<AuthSession, Long> {

    Optional<AuthSession>
    findByTokenHashAndRevokedAtIsNullAndExpiresAtAfter(
            String tokenHash,
            Instant now
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AuthSession>
    findByRefreshTokenHashAndRevokedAtIsNullAndRefreshExpiresAtAfter(
            String refreshTokenHash,
            Instant now
    );
}
