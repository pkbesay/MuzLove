package com.muzlove.backend;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
    name = "user_sessions",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_user_sessions_token_hash",
            columnNames = "token_hash"
        ),
        @UniqueConstraint(
            name = "uk_user_sessions_refresh_token_hash",
            columnNames = "refresh_token_hash"
        )
    },
    indexes = {
        @Index(
            name = "idx_user_sessions_user_id",
            columnList = "user_id"
        )
    }
)
public class AuthSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    // Access Token hash
    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    // Refresh Token hash
    @Column(name = "refresh_token_hash", length = 64)
    private String refreshTokenHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    // Access Token expiration
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    // Refresh Token expiration (sliding 30-day idle timeout)
    @Column(name = "refresh_expires_at")
    private Instant refreshExpiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected AuthSession() {
    }

    // Backward-compatible constructor
    public AuthSession(
            User user,
            String tokenHash,
            Instant createdAt,
            Instant expiresAt
    ) {
        this.user = user;
        this.tokenHash = tokenHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    // Constructor for sessions with both tokens
    public AuthSession(
            User user,
            String tokenHash,
            Instant createdAt,
            Instant expiresAt,
            String refreshTokenHash,
            Instant refreshExpiresAt
    ) {
        this.user = user;
        this.tokenHash = tokenHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.refreshTokenHash = refreshTokenHash;
        this.refreshExpiresAt = refreshExpiresAt;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public void rotateTokens(
            String newTokenHash,
            Instant newExpiresAt,
            String newRefreshTokenHash,
            Instant newRefreshExpiresAt
    ) {
        this.tokenHash = newTokenHash;
        this.expiresAt = newExpiresAt;
        this.refreshTokenHash = newRefreshTokenHash;
        this.refreshExpiresAt = newRefreshExpiresAt;
    }

    /**
     * Extends the refresh-token idle timeout after a successful authenticated
     * request. An expired or legacy refresh session must never be revived.
     */
    public void extendRefreshExpiry(
            Instant now,
            Instant newRefreshExpiresAt
    ) {
        if (refreshTokenHash != null
                && refreshExpiresAt != null
                && refreshExpiresAt.isAfter(now)
                && newRefreshExpiresAt != null
                && newRefreshExpiresAt.isAfter(refreshExpiresAt)) {
            this.refreshExpiresAt = newRefreshExpiresAt;
        }
    }

    public void revoke(Instant time) {
        if (revokedAt == null) {
            revokedAt = time;
        }
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public String getRefreshTokenHash() {
        return refreshTokenHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRefreshExpiresAt() {
        return refreshExpiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
