package com.nammakovai.user;

import com.nammakovai.common.exception.UnauthorizedException;
import com.nammakovai.user.dto.UserResponse;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository users;
    private final RoleRepository roles;

    public UserService(UserRepository users, RoleRepository roles) {
        this.users = users;
        this.roles = roles;
    }

    /**
     * Saves a new account. If the e-mail is taken, the database rule uq_users_email
     * rejects it. Checking first with a SELECT would not be safe: two people could
     * pass that check at the same moment.
     */
    @Transactional
    public User create(String email, String passwordHash, String displayName, Set<RoleName> roleNames) {
        Set<Role> found = roles.findByNameIn(roleNames);
        if (found.size() != roleNames.size()) {
            throw new IllegalStateException("Missing roles in the database: " + roleNames);
        }
        return users.saveAndFlush(new User(email, passwordHash, displayName, found));
    }

    @Transactional(readOnly = true)
    public UserResponse getProfile(Long userId) {
        return UserResponse.from(loadActive(userId));
    }

    @Transactional
    public UserResponse rename(Long userId, String newDisplayName) {
        User user = loadActive(userId);
        // No save() needed: Hibernate writes changed entities when the transaction ends.
        user.rename(newDisplayName);
        return UserResponse.from(user);
    }

    /** An access token stays valid for up to 15 minutes, so the account may be disabled by now. */
    private User loadActive(Long userId) {
        return users.findWithRolesById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new UnauthorizedException("This account is no longer available."));
    }
}
