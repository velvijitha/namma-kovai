package com.nammakovai.auth;

import com.nammakovai.auth.dto.ChangePasswordRequest;
import com.nammakovai.auth.dto.LoginRequest;
import com.nammakovai.auth.dto.RegisterRequest;
import com.nammakovai.common.exception.InvalidFieldException;
import com.nammakovai.common.exception.UnauthorizedException;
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
 */
@Service
public class AuthService {

    private final UserService userService;
    private final UserRepository users;
    private final SessionService sessions;
    private final PasswordEncoder passwordEncoder;
    private final String dummyHash;

    AuthService(UserService userService, UserRepository users, SessionService sessions,
            PasswordEncoder passwordEncoder) {
        this.userService = userService;
        this.users = users;
        this.sessions = sessions;
        this.passwordEncoder = passwordEncoder;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /** Creates a citizen account and logs it in. */
    Session register(RegisterRequest request) {
        String hash = passwordEncoder.encode(request.password());
        User user = userService.create(request.email(), hash, request.displayName(), Set.of(RoleName.CITIZEN));
        return sessions.open(user.getId(), hash);
    }

    Session login(LoginRequest request) {
        Optional<User> user = users.findByEmail(request.email());
        // For an unknown e-mail we check a dummy hash, so both cases take equally long.
        // Otherwise the response time would reveal which e-mail addresses have an account.
        String hash = user.map(User::getPasswordHash).orElse(dummyHash);
        boolean passwordCorrect = passwordEncoder.matches(request.password(), hash);

        if (user.isEmpty() || !passwordCorrect || !user.get().isActive()) {
            // One message for every reason, so it gives no hints either.
            throw new UnauthorizedException("Invalid e-mail or password.");
        }
        return sessions.open(user.get().getId(), hash);
    }

    Session changePassword(Long userId, ChangePasswordRequest request) {
        String currentHash = users.findById(userId)
                .map(User::getPasswordHash)
                .orElseThrow(() -> new UnauthorizedException("This account is no longer available."));
        // Asking again protects an account left open on a shared computer.
        if (!passwordEncoder.matches(request.currentPassword(), currentHash)) {
            throw new InvalidFieldException("currentPassword", "is not correct");
        }
        return sessions.changePassword(userId, currentHash, passwordEncoder.encode(request.newPassword()));
    }
}
