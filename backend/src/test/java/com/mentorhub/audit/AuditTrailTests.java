package com.mentorhub.audit;

import static org.assertj.core.api.Assertions.assertThat;

import com.mentorhub.shared.CountedItems;
import com.mentorhub.support.IntegrationTest;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
class AuditTrailTests {

    @Autowired
    AuditLog auditLog;

    @Autowired
    JsonMapper jsonMapper;

    @Autowired
    TransactionTemplate transactions;

    @Test
    void storesAChangeWithoutFieldsAsEmptyDetailsAndReadsItBack() {
        AuditTrail<TestChange> trail =
                new AuditTrail<>(auditLog, jsonMapper, "TEST", Map.of("TEST_CLOSED", TestChange.Closed.class));
        UUID subject = UUID.randomUUID();

        transactions.executeWithoutResult(
                status -> trail.record(null, subject, "TEST_CLOSED", new TestChange.Closed()));

        assertThat(auditLog.findBySubject("TEST", subject, 0, 10).items())
                .singleElement()
                .satisfies(entry -> assertThat(entry.details()).isEmpty());
        CountedItems<RecordedChange<TestChange>> changes = trail.find(subject, 0, 10);
        assertThat(changes.items()).extracting(RecordedChange::change).containsExactly(new TestChange.Closed());
        assertThat(changes.totalItems()).isEqualTo(1);
    }

    sealed interface TestChange {
        record Closed() implements TestChange {}
    }
}
