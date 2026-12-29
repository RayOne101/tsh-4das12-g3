package tn.esprit.tsh.transport.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static tn.esprit.tsh.transport.event.TransportEventOutbox.EventType.TRANSPORT_REQUEST_CREATED;
import static tn.esprit.tsh.transport.event.TransportEventOutbox.EventType.TRANSPORT_REQUEST_UPDATED;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionTemplate;

class TransportEventOutboxTests {
    private static final String TOPIC = "transport-events";
    private final ObjectMapper json = new ObjectMapper();
    private EmbeddedDatabase database;
    private JdbcClient jdbc;
    private TransactionTemplate transactions;
    private TransportEventOutbox outbox;
    private TransportEventDispatcher dispatcher;
    private KafkaTemplate<String, String> kafka;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        database = new EmbeddedDatabaseBuilder()
                .setType(EmbeddedDatabaseType.H2).generateUniqueName(true).addScript("schema.sql").build();
        jdbc = JdbcClient.create(database);
        transactions = new TransactionTemplate(new DataSourceTransactionManager(database));
        kafka = mock(KafkaTemplate.class);
        outbox = new TransportEventOutbox(jdbc, json);
        dispatcher = new TransportEventDispatcher(jdbc, kafka, transactions, TOPIC);
    }

    @AfterEach
    void closeDatabase() {
        if (database != null) {
            database.shutdown();
        }
    }

    @Test
    void skipsEventsFromRolledBackChanges() {
        transactions.executeWithoutResult(status -> {
            outbox.record(TRANSPORT_REQUEST_CREATED, UUID.randomUUID(), null, null, null);
            status.setRollbackOnly();
        });

        dispatcher.dispatch();

        assertThat(pendingCount()).isZero();
        verifyNoInteractions(kafka);
    }

    @Test
    void retriesWithTheSameEventIdAndKeepsOrderForARequest() throws Exception {
        UUID requestId = UUID.randomUUID();
        transactions.executeWithoutResult(status -> {
            outbox.record(TRANSPORT_REQUEST_CREATED, requestId, null, null, null);
            outbox.record(TRANSPORT_REQUEST_UPDATED, requestId, null, null, null);
        });
        when(kafka.send(eq(TOPIC), eq(requestId.toString()), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Broker indisponible")))
                .thenReturn(CompletableFuture.completedFuture(null));

        dispatcher.dispatch();
        assertThat(pendingCount()).isEqualTo(2);
        dispatcher.dispatch();
        assertThat(pendingCount()).isZero();

        var payload = ArgumentCaptor.forClass(String.class);
        verify(kafka, times(3)).send(eq(TOPIC), eq(requestId.toString()), payload.capture());
        var transmissions = payload.getAllValues();
        assertThat(transmissions.get(0)).isEqualTo(transmissions.get(1));
        var created = json.readTree(transmissions.get(1));
        var updated = json.readTree(transmissions.get(2));
        assertThat(created.path("requestId").asText()).isEqualTo(requestId.toString());
        assertThat(created.path("eventType").asText()).isEqualTo(TRANSPORT_REQUEST_CREATED.name());
        assertThat(updated.path("eventType").asText()).isEqualTo(TRANSPORT_REQUEST_UPDATED.name());
        assertThat(UUID.fromString(created.path("eventId").asText()))
                .isNotEqualTo(UUID.fromString(updated.path("eventId").asText()));
        assertThat(Instant.parse(created.path("occurredAt").asText())).isNotNull();
    }

    private long pendingCount() {
        return jdbc.sql("SELECT COUNT(*) FROM transport_event_outbox").query(Long.class).single();
    }
}
