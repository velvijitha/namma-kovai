package com.nammakovai.auth;

import com.nammakovai.auth.dto.AuthResponse;
import com.nammakovai.common.exception.UnauthorizedException;
import com.nammakovai.security.AccessTokenService;
import com.nammakovai.security.AppSecurityProperties;
import com.nammakovai.user.User;
import com.nammakovai.user.UserRepository;
import com.nammakovai.user.dto.UserResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Starts, continues and ends login sessions. A session is one login in one browser:
 * a chain of refresh tokens, each exchanged once for the next one.
 */
@Service
public class SessionService {

    private static final Logger log = LoggerFactory.getLogger(SessionService.class);

    /**
     * A browser may send the same token twice within moments: several tabs open at once,
     * or the page reloaded before the answer to the first refresh arrived, so the browser
     * never got its new cookie. Within these seconds a used token gets the same answer again.
     */
    private static final Duration RETRY_WINDOW = Duration.ofSeconds(30);

    private final UserRepository users;
    private final RefreshTokenRepository tokens;
    private final AccessTokenService accessTokens;
    private final AppSecurityProperties properties;
    private final SecretKey successorKey;
    private final SecureRandom random = new SecureRandom();

    SessionService(UserRepository users, RefreshTokenRepository tokens, AccessTokenService accessTokens,
            AppSecurityProperties properties, SecretKey jwtKey) {
        this.users = users;
        this.tokens = tokens;
        this.accessTokens = accessTokens;
        this.properties = properties;
        this.successorKey = successorKey(jwtKey);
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
        return startSession(user);
    }

    /**
     * Exchanges a refresh token for the next one of its session.
     * noRollbackFor: the theft case deletes the session AND throws an error. Normally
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

        if (token.getUsedAt() != null && token.getUsedAt().isBefore(now.minus(RETRY_WINDOW))) {
            // The real browser has had the next token for a while, so someone copied this one.
            // We cannot tell which side is the thief: end this login for both. The user's other
            // logins never had this token, so they stay.
            log.warn("Used refresh token was sent again, ending login session {} of user {}",
                    token.getSessionId(), userId);
            tokens.deleteAllOfSession(token.getSessionId());
            throw sessionEnded();
        }
        if (token.isExpired(now) || !user.isActive()) {
            throw sessionEnded();
        }
        String next = successorOf(refreshToken);
        if (token.getUsedAt() == null) {
            token.markUsed(now);
            tokens.save(new RefreshToken(userId, token.getSessionId(), sha256(next),
                    now.plus(properties.refreshTokenTtl())));
        } else if (!tokens.existsByTokenHash(sha256(next))) {
            throw sessionEnded(); // a repeat, but this login was ended in the meantime
        }
        return session(user, next);
    }

    /** Logs out this browser: every token of its session. Other devices stay logged in. */
    @Transactional
    public void close(String refreshToken) {
        String hash = sha256(refreshToken);
        // Wait for a refresh that is running right now, so the token it creates is deleted too.
        tokens.findUserIdByTokenHash(hash).flatMap(users::findByIdForUpdate);
        tokens.findSessionIdByTokenHash(hash).ifPresent(tokens::deleteAllOfSession);
    }

    /** Saves a new password, ends every session on every device and starts a fresh one here. */
    @Transactional
    public Session changePassword(Long userId, String checkedHash, String newHash) {
        User user = lockAndVerify(userId, checkedHash);
        user.changePasswordHash(newHash);
        // Deleted, not marked as used: otherwise the next request from your phone would
        // look like a stolen token and log this browser out as well.
        tokens.deleteAllOfUser(userId);
        return startSession(user);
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

    /** A new login: a new session whose first token is random. */
    private Session startSession(User user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new RefreshToken(user.getId(), UUID.randomUUID(), sha256(refreshToken),
                Instant.now().plus(properties.refreshTokenTtl())));
        return session(user, refreshToken);
    }

    private Session session(User user, String refreshToken) {
        AuthResponse body = new AuthResponse(accessTokens.createFor(user),
                properties.accessTokenTtl().toSeconds(), UserResponse.from(user));
        return new Session(body, refreshToken);
    }

    /**
     * The token that follows this one. It is computed, not random, so asking twice gives the
     * same answer: a browser that lost the first answer still ends up with the right cookie.
     * Without the server's key nobody can work it out from the old token.
     */
    private String successorOf(String refreshToken) {
        byte[] next = hmac(successorKey, refreshToken);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(next);
    }

    /** A key of its own, made from the JWT key, so tokens and JWT signatures never share one. */
    private static SecretKey successorKey(SecretKey jwtKey) {
        return new SecretKeySpec(hmac(jwtKey, "namma-kovai refresh token successors"), "HmacSHA256");
    }

    private static byte[] hmac(SecretKey key, String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException("Every Java version has HmacSHA256", impossible);
        }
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
