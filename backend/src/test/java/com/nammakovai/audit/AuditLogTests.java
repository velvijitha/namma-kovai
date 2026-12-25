package com.nammakovai.audit;

import static com.nammakovai.support.TestAdmin.newName;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;
import com.nammakovai.support.TestAdmin.CreatedPlace;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.IllegalTransactionStateException;

/** Every admin change leaves a trace, and the trace cannot be separated from the change. */
@IntegrationTest
class AuditLogTests {

    @Autowired
    private TestAdmin admin;

    @Autowired
    private AuditService audit;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void remembersWhoChangedWhat() {
        String oldName = newName("Before");
        String newName = newName("After");
        CreatedPlace place = admin.draftDestination(oldName);
        MvcTestResult change = admin.put("/destinations/" + place.id(),
                admin.destinationJson(newName, "temples", place.version()));
        assertThat(change).hasStatusOk();

        MvcTestResult log = admin.get("/audit-logs?entityType=PLACE&entityId=" + place.id());

        assertThat(log).hasStatusOk();
        assertThat(log).bodyJson().extractingPath("$.items[*].action").asArray().containsExactly("UPDATE", "CREATE");
        assertThat(log).bodyJson().extractingPath("$.items[0].before.details.name").isEqualTo(oldName);
        assertThat(log).bodyJson().extractingPath("$.items[0].after.details.name").isEqualTo(newName);
        assertThat(log).bodyJson().extractingPath("$.items[1].before").isNull();
        assertThat(log).bodyJson().extractingPath("$.items[0].actorId").isEqualTo(1);
        assertThat(log).bodyJson().extractingPath("$.items[0].actorName").asString().isNotBlank();
        assertThat(log).bodyJson().extractingPath("$.items[0].ipAddress")
                .isEqualTo(change.getRequest().getRemoteAddr());
        assertThat(log).bodyJson().extractingPath("$.items[0].requestId")
                .isEqualTo(change.getResponse().getHeader("X-Request-Id"));
        assertThat(log).bodyJson().extractingPath("$.totalItems").isEqualTo(2);
    }

    @Test
    void savingWithoutChangingAnythingIsNotLogged() {
        String name = newName("Same");
        CreatedPlace place = admin.draftDestination(name);

        assertThat(admin.put("/destinations/" + place.id(),
                admin.destinationJson(name, "temples", place.version()))).hasStatusOk();
        assertThat(admin.auditRows("PLACE", place.id())).isEqualTo(1);
    }

    /** If the entry cannot be written, the change must not happen either. */
    @Test
    void withoutAnEntryThereIsNoChange() {
        CreatedPlace place = admin.draftDestination(newName("Unlogged"));
        jdbc.execute("ALTER TABLE audit_logs ADD CONSTRAINT test_block CHECK (entity_id <> " + place.id()
                + ") NOT VALID");
        try {
            assertThat(admin.post("/places/" + place.id() + "/publish", null)).hasStatus(400);
        } finally {
            jdbc.execute("ALTER TABLE audit_logs DROP CONSTRAINT test_block");
        }
        assertThat(admin.get("/places/" + place.id())).bodyJson().extractingPath("$.status").isEqualTo("DRAFT");
    }

    @Test
    void refusesToLogOutsideATransaction() {
        assertThatThrownBy(() -> audit.record(AuditAction.UPDATE, AuditEntity.PLACE, 1L, null, Map.of("a", 1)))
                .isInstanceOf(IllegalTransactionStateException.class);
    }
}
