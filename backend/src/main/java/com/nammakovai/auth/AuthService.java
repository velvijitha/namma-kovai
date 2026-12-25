package com.nammakovai.auth;

import com.nammakovai.auth.dto.ChangePasswordRequest;
import com.nammakovai.auth.dto.LoginRequest;
import com.nammakovai.auth.dto.RegisterRequest;
import com.nammakovai.common.exception.InvalidFieldException;
import com.nammakovai.common.exception.UnauthorizedException;
import com.nammakovai.security.Limit;
import com.nammakovai.security.RateLimiter;
import com.nammakovai.user.RoleName;
import com.nammakovai.user.User;
import com.nammakovai.user.UserRepository;
import com.nammakovai.user.UserService;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Everything that handles a plain password. These methods are not @Transactional on
 * purpose: BCrypt needs a noticeable part of a second, and a transaction would keep
 * one of our 10 database connections busy for all that time.
 *
 * BCrypt being slow also means that a flood of log-ins could keep the processor busy. So every
 * attempt is counted first, and refused before BCrypt starts when there were too many.
 */
@Service
public class AuthService {

    private final UserService userService;
    private final UserRepository users;
    private final SessionService sessions;
    private final PasswordEncoder passwordEncoder;
    private final RateLimiter limiter;
    private final String dummyHash;

    AuthService(UserService userService, UserRepository users, SessionService sessions,
            PasswordEncoder passwordEncoder, RateLimiter limiter) {
        this.userService = userService;
        this.users = users;
        this.sessions = sessions;
        this.passwordEncoder = passwordEncoder;
        this.limiter = limiter;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /** Creates a citizen account and logs it in. */
    Session register(RegisterRequest request, String address) {
        limiter.check(Limit.REGISTER, address);
        String hash = passwordEncoder.encode(request.password());
        User user = userService.create(request.email(), hash, request.displayName(), Set.of(RoleName.CITIZEN));
        return sessions.open(user.getId(), hash);
    }

    Session login(LoginRequest request, String address) {
        // The narrowest limit first. An attempt it refuses is not counted by the others, so one
        // stranger cannot use up all the attempts of somebody else's account.
        String accountFromHere = request.email() + " " + address;
        limiter.check(Limit.LOGIN, accountFromHere);
        limiter.check(Limit.LOGIN_ADDRESS, address);
        limiter.check(Limit.LOGIN_ACCOUNT, request.email());

        Optional<User> user = users.findByEmail(request.email());
        // For an unknown e-mail we check a dummy hash, so both cases take equally long.
        // Otherwise the response time would reveal which e-mail addresses have an account.
        String hash = user.map(User::getPasswordHash).orElse(dummyHash);
        boolean passwordCorrect = passwordEncoder.matches(request.password(), hash);

        if (user.isEmpty() || !passwordCorrect || !user.get().isActive()) {
            // One message for every reason, so it gives no hints either.
            throw new UnauthorizedException("Invalid e-mail or password.");
        }
        limiter.forget(Limit.LOGIN, accountFromHere);
        return sessions.open(user.get().getId(), hash);
    }

    Session changePassword(Long userId, ChangePasswordRequest request) {
        limiter.check(Limit.CHANGE_PASSWORD, userId.toString());
        String currentHash = users.findById(userId)
                .map(User::getPasswordHash)
                .orElseThrow(() -> new UnauthorizedException("This account is no longer available."));
        // Asking again protects an account left open on a shared computer.
        if (!passwordEncoder.matches(request.currentPassword(), currentHash)) {
            throw new InvalidFieldException("currentPassword", "is not correct");
        }
        limiter.forget(Limit.CHANGE_PASSWORD, userId.toString());
        return sessions.changePassword(userId, currentHash, passwordEncoder.encode(request.newPassword()));
    }
}
