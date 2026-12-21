package com.nammakovai.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Query("select t.userId from RefreshToken t where t.tokenHash = :tokenHash")
    Optional<Long> findUserIdByTokenHash(String tokenHash);

    @Query("select t.sessionId from RefreshToken t where t.tokenHash = :tokenHash")
    Optional<UUID> findSessionIdByTokenHash(String tokenHash);

    boolean existsByTokenHash(String tokenHash);

    /** Ends one login: every token of that session, used or not. */
    @Modifying(flushAutomatically = true)
    @Query("delete from RefreshToken t where t.sessionId = :sessionId")
    int deleteAllOfSession(UUID sessionId);

    @Modifying(flushAutomatically = true)
    @Query("delete from RefreshToken t where t.userId = :userId")
    int deleteAllOfUser(Long userId);

    @Modifying(flushAutomatically = true)
    @Query("delete from RefreshToken t where t.expiresAt < :now")
    int deleteExpired(Instant now);
}
