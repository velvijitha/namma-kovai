package com.nammakovai.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestBrowser;
import com.nammakovai.support.TestBrowser.Login;
import com.nammakovai.user.UserRepository;
import com.nammakovai.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/** @Transactional on a test undoes its database changes afterwards, so the real test admin stays. */
@IntegrationTest
class InitialAdminCreatorTests {

    private static final String ADMINS = """
            SELECT count(*) FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE r.name = 'ADMIN'""";

    @Autowired
    private TestBrowser browser;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private UserRepository users;
    @Autowired
    private UserService userService;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JdbcClient jdbcClient;

    @Test
    void startingTheAppCreatedOneAdminAndAnAuditEntry() {
        assertThat(count(ADMINS)).isEqualTo(1);
        assertThat(count("""
                SELECT count(*) FROM audit_logs a JOIN users u ON u.id = a.entity_id
                WHERE a.entity_type = 'USER' AND a.action = 'CREATE' AND a.actor_user_id IS NULL
                  AND u.email = 'admin@test.example'""")).isEqualTo(1);
    }

    @Test
    void doesNothingWhenAnAdminExists() {
        creator("second-admin@test.example", "long enough password").run(null);

        assertThat(count(ADMINS)).isEqualTo(1);
        assertThat(users.findByEmail("second-admin@test.example")).isEmpty();
    }

    @Test
    @Transactional
    void neverPromotesAnExistingAccount() {
        Login stranger = browser.registerNewUser();
        removeAllAdmins();

        creator(stranger.email(), "long enough password").run(null);

        assertThat(count(ADMINS)).isZero();
    }

    @Test
    @Transactional
    void skipsWhenNotConfiguredAndRefusesAWeakPassword() {
        removeAllAdmins();

        creator("", "").run(null);
        assertThat(count(ADMINS)).isZero();

        assertThatIllegalStateException()
                .isThrownBy(() -> creator("boss@test.example", "short").run(null))
                .withMessageContaining("ADMIN_PASSWORD");
    }

    private InitialAdminCreator creator(String email, String password) {
        return new InitialAdminCreator(
                new InitialAdminProperties(email, password), users, userService, passwordEncoder, jdbcClient);
    }

    private void removeAllAdmins() {
        jdbc.update("DELETE FROM user_roles WHERE role_id = (SELECT id FROM roles WHERE name = 'ADMIN')");
    }

    private Integer count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }
}
