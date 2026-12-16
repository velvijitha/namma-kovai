package com.nammakovai.auth;

import com.nammakovai.common.validation.PasswordRules;
import com.nammakovai.user.RoleName;
import com.nammakovai.user.User;
import com.nammakovai.user.UserRepository;
import com.nammakovai.user.UserService;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first administrator when the app starts. This is the only way to get an
 * admin account: there is no public "register as admin". Does nothing once one exists.
 */
@Component
public class InitialAdminCreator implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InitialAdminCreator.class);

    private final InitialAdminProperties properties;
    private final UserRepository users;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JdbcClient jdbc;

    public InitialAdminCreator(InitialAdminProperties properties, UserRepository users, UserService userService,
            PasswordEncoder passwordEncoder, JdbcClient jdbc) {
        this.properties = properties;
        this.users = users;
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.existsByRoles_Name(RoleName.ADMIN)) {
            return;
        }
        if (!properties.isConfigured()) {
            log.warn("There is no administrator yet. Set ADMIN_EMAIL and ADMIN_PASSWORD and restart to create one.");
            return;
        }
        PasswordRules.problemWith(properties.password()).ifPresent(problem -> {
            throw new IllegalStateException("ADMIN_PASSWORD " + problem);
        });
        String email = properties.email().strip().toLowerCase(Locale.ROOT);
        if (users.findByEmail(email).isPresent()) {
            // Never promote an existing account: a stranger may have signed up with this
            // address before us, and would become administrator.
            log.error("ADMIN_EMAIL already belongs to a normal account. No administrator was created.");
            return;
        }
        User admin = userService.create(email, passwordEncoder.encode(properties.password()),
                "Administrator", Set.of(RoleName.CITIZEN, RoleName.ADMIN));
        // actor_user_id stays NULL, which means "the system itself".
        jdbc.sql("""
                INSERT INTO audit_logs (action, entity_type, entity_id, after_state)
                VALUES ('CREATE', 'USER', :id, '{"roles": ["CITIZEN", "ADMIN"]}'::jsonb)
                """).param("id", admin.getId()).update();
        log.info("Created the first administrator (user {})", admin.getId());
    }
}
