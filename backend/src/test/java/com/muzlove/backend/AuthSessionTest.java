package com.muzlove.backend;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AuthSessionTest {

    @Test
    void extendsRefreshExpiryAfterSuccessfulActivity() {
        Instant createdAt = Instant.parse("2026-01-01T00:00:00Z");
        Instant initialRefreshExpiry = Instant.parse("2026-01-31T00:00:00Z");
        Instant activityAt = Instant.parse("2026-01-10T12:00:00Z");
        Instant expectedExpiry = Instant.parse("2026-02-09T12:00:00Z");

        AuthSession session = new AuthSession(
                null,
                "access-hash",
                createdAt,
                createdAt.plusSeconds(900),
                "refresh-hash",
                initialRefreshExpiry
        );

        session.extendRefreshExpiry(activityAt, expectedExpiry);

        assertEquals(expectedExpiry, session.getRefreshExpiresAt());
    }

    @Test
    void doesNotReviveAnAlreadyExpiredRefreshSession() {
        Instant createdAt = Instant.parse("2026-01-01T00:00:00Z");
        Instant expiredAt = Instant.parse("2026-01-31T00:00:00Z");
        Instant activityAt = Instant.parse("2026-02-01T00:00:00Z");
        Instant proposedExpiry = Instant.parse("2026-03-03T00:00:00Z");

        AuthSession session = new AuthSession(
                null,
                "access-hash",
                createdAt,
                createdAt.plusSeconds(900),
                "refresh-hash",
                expiredAt
        );

        session.extendRefreshExpiry(activityAt, proposedExpiry);

        assertEquals(expiredAt, session.getRefreshExpiresAt());
    }

    @Test
    void doesNotExtendLegacySessionWithoutRefreshToken() {
        Instant createdAt = Instant.parse("2026-01-01T00:00:00Z");

        AuthSession session = new AuthSession(
                null,
                "access-hash",
                createdAt,
                createdAt.plusSeconds(900)
        );

        session.extendRefreshExpiry(
                createdAt.plusSeconds(60),
                createdAt.plusSeconds(60 + 30L * 24 * 60 * 60)
        );

        assertEquals(null, session.getRefreshExpiresAt());
    }
}
