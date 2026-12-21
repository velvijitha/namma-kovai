package com.nammakovai.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * One refresh token, stored only as a hash. A row can be in two states:
 * unused, or used (it was exchanged for the next token of its session).
 * Ending a session deletes all of its rows.
 */
@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    /** The login this token belongs to: one browser, from login to logout. */
    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "token_hash", nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    /**
     * Set at the moment the token is exchanged for the next one. For a few seconds after that,
     * sending it again returns the same next token; later, it means the token was copied.
     */
    @Column(name = "revoked_at")
    private Instant usedAt;

    protected RefreshToken() {
    }

    RefreshToken(Long userId, UUID sessionId, String tokenHash, Instant expiresAt) {
        this.userId = userId;
        this.sessionId = sessionId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    boolean isExpired(Instant now) {
        return !expiresAt.isAfter(now);
    }

    void markUsed(Instant now) {
        this.usedAt = now;
    }

    Instant getUsedAt() {
        return usedAt;
    }

    UUID getSessionId() {
        return sessionId;
    }
}
