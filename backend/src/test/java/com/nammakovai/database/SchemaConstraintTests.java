package com.nammakovai.database;

import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.support.TestContainersConfig;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Migrates an empty PostgreSQL with Flyway, then runs the 104 checks in
 * db/schema_tests.sql. It has its own container because those checks expect a
 * database that holds only the reference data from V2.
 */
@Testcontainers
class SchemaConstraintTests {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer(TestContainersConfig.POSTGRES_IMAGE);

    @Test
    void everySchemaRuleWorks() throws Exception {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();

        postgres.copyFileToContainer(MountableFile.forClasspathResource("db/schema_tests.sql"), "/tmp/schema_tests.sql");
        ExecResult result = postgres.execInContainer("psql", "-U", postgres.getUsername(),
                "-d", postgres.getDatabaseName(), "-v", "ON_ERROR_STOP=1", "-q", "-f", "/tmp/schema_tests.sql");

        // psql prints NOTICE and ERROR lines on stderr, so a failure shows exactly which check broke.
        assertThat(result.getExitCode()).as(result.getStderr()).isZero();
        assertThat(result.getStderr()).contains("ALL 104 SCHEMA CHECKS PASSED");
    }
}
