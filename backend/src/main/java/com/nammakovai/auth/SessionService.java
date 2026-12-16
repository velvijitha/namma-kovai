package com.nammakovai.auth;

import com.nammakovai.auth.dto.AuthResponse;
import com.nammakovai.common.exception.UnauthorizedException;
import com.nammakovai.security.AccessTokenService;
import com.nammakovai.security.AppSecurityProperties;
import com.nammakovai.user.User;
import com.nammakovai.user.UserRepository;
import com.nammakovai.user.dto.UserResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Starts, continues and ends login sessions. Each session is a chain of refresh
 * tokens: every token works once and is exchanged for the next one.
 */
@Service
public class SessionService {

    private static final Logger log = LoggerFactory.getLogger(SessionService.class);

    /**
     * Two browser tabs may send the same token at nearly the same time. Only the first
     * gets a new one. Within these seconds the second is refused, but not called a thief.
     */
    private static final Duration DOUBLE_USE_GRACE = Duration.ofSeconds(10);

    private final UserRepository users;
    private final RefreshTokenRepository tokens;
    private final AccessTokenService accessTokens;
    private final AppSecurityProperties properties;
    private final SecureRandom random = new SecureRandom();

    SessionService(UserRepository users, RefreshTokenRepository tokens,
            AccessTokenService accessTokens, AppSecurityProperties properties) {
        this.users = users;
        this.tokens = tokens;
        this.accessTokens = accessTokens;
        this.properties = properties;
    }

    /**
     * Starts a session after the password was checked.
     *
     * @param checkedHash the hash the password was checked against. If it has changed since,
     *                    someone changed the password in that very moment and the login is void.
     */
    @Transactional
    public Session open(Long userId, String checkedHash) {
        User user = lockAndVerify(userId, checkedHash);
        user.recordLogin(Instant.now());
        return issueTokens(user);
    }

    /**
     * Exchanges a refresh token for a new one.
     * noRollbackFor: the theft case deletes the sessions AND throws an error. Normally
     * an error undoes all database changes, which would bring the stolen session back.
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public Session refresh(String refreshToken) {
        String hash = sha256(refreshToken);
        Long userId = tokens.findUserIdByTokenHash(hash).orElseThrow(SessionService::sessionEnded);
        User user = users.findByIdForUpdate(userId).orElseThrow(SessionService::sessionEnded);
        // Read the token only now: while we waited for the lock it may have been used or deleted.
        RefreshToken token = tokens.findByTokenHash(hash).orElseThrow(SessionService::sessionEnded);
        Instant now = Instant.now();

        if (token.getUsedAt() != null) {
            if (token.getUsedAt().isBefore(now.minus(DOUBLE_USE_GRACE))) {
                // The real browser always has the newest token, so someone copied an old one.
                // We cannot tell which side is the thief: end every session of this user.
                log.warn("Used refresh token was sent again, ending all sessions of user {}", userId);
                tokens.deleteAllOfUser(userId);
            }
            throw sessionEnded();
        }
        if (token.isExpired(now) || !user.isActive()) {
            throw sessionEnded();
        }
        token.markUsed(now);
        return issueTokens(user);
    }

    /** Logs out this browser only. Other devices stay logged in. */
    @Transactional
    public void close(String refreshToken) {
        tokens.deleteByTokenHash(sha256(refreshToken));
    }

    /** Saves a new password, ends every session on every device and starts a fresh one here. */
    @Transactional
    public Session changePassword(Long userId, String checkedHash, String newHash) {
        User user = lockAndVerify(userId, checkedHash);
        user.changePasswordHash(newHash);
        // Deleted, not marked as used: otherwise the next request from your phone would
        // look like a stolen token and log this browser out as well.
        tokens.deleteAllOfUser(userId);
        return issueTokens(user);
    }

    /** Removes expired tokens every night, so the table does not grow forever. */
    @Scheduled(cron = "0 30 3 * * *", zone = "Asia/Kolkata")
    @Transactional
    public void deleteExpiredTokens() {
        log.info("Deleted {} expired refresh tokens", tokens.deleteExpired(Instant.now()));
    }

    private User lockAndVerify(Long userId, String checkedHash) {
        return users.findByIdForUpdate(userId)
                .filter(user -> user.isActive() && user.getPasswordHash().equals(checkedHash))
                .orElseThrow(SessionService::sessionEnded);
    }

    private Session issueTokens(User user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new RefreshToken(user.getId(), sha256(refreshToken),
                Instant.now().plus(properties.refreshTokenTtl())));

        AuthResponse body = new AuthResponse(accessTokens.createFor(user),
                properties.accessTokenTtl().toSeconds(), UserResponse.from(user));
        return new Session(body, refreshToken);
    }

    /**
     * A fast hash is fine here, unlike for passwords: the token is 256 random bits,
     * so there is nothing to guess.
     */
    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Every Java version has SHA-256", impossible);
        }
    }

    private static UnauthorizedException sessionEnded() {
        return new UnauthorizedException("Your session has ended. Please log in again.");
    }
}
