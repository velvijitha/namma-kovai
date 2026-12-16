package com.nammakovai.database;

import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.annotation.Transactional;

/** The made-up places for development. @Transactional removes them again after the test. */
@IntegrationTest
@Transactional
class SampleDataTests {

    private static final String SAMPLES = "SELECT count(*) FROM places WHERE source = 'Sample data for development'";

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void loadsOnceAndIsClearlyMarkedAsFake() {
        assertThat(jdbc.queryForObject(SAMPLES, Integer.class)).as("never loaded outside dev").isZero();

        runScript();
        runScript(); // Flyway runs it again after every edit of the file

        assertThat(jdbc.queryForObject(SAMPLES, Integer.class)).isEqualTo(9);
        assertThat(jdbc.queryForObject(SAMPLES + " AND (name NOT LIKE 'Sample %' OR review_count > 0)"
                + " AND short_description NOT LIKE '%does not exist%'", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM restaurant_cuisines rc JOIN places p"
                + " ON p.id = rc.restaurant_id WHERE p.name LIKE 'Sample %'", Integer.class)).isEqualTo(5);
    }

    private void runScript() {
        jdbc.execute((java.sql.Connection connection) -> {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/dev-data/R__sample_places.sql"));
            return null;
        });
    }
}
