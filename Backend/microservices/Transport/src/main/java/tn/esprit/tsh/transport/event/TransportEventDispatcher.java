package tn.esprit.tsh.transport.event;

import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@ConditionalOnProperty(name = "transport.events.enabled", havingValue = "true", matchIfMissing = true)
class TransportEventDispatcher {
    private static final Logger LOG = LoggerFactory.getLogger(TransportEventDispatcher.class);
    private static final int BATCH_SIZE = 20;

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate transactions;
    private final String topic;

    TransportEventDispatcher(JdbcClient jdbc, KafkaTemplate<String, String> kafka, TransactionTemplate transactions,
                             @Value("${transport.events.topic:transport-events}") String topic) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.transactions = transactions;
        this.topic = topic;
    }

    @Scheduled(fixedDelayString = "${transport.events.dispatch-delay-ms:1000}")
    void dispatch() {
        try {
            for (int published = 0; published < BATCH_SIZE; published++) {
                if (!Boolean.TRUE.equals(transactions.execute(status -> publishNext()))) {
                    return;
                }
            }
        } catch (RuntimeException failure) {
            LOG.warn("Publication Transport reportée sur {} : {}", topic, failure.toString());
        }
    }

    private boolean publishNext() {
        var pending = jdbc.sql("""
                SELECT sequence_number, event_key, payload
                FROM transport_event_outbox
                ORDER BY sequence_number
                LIMIT 1 FOR UPDATE
                """).query(PendingEvent.class).optional();
        if (pending.isEmpty()) {
            return false;
        }
        var event = pending.get();
        try {
            kafka.send(topic, event.eventKey().toString(), event.payload()).get(12, TimeUnit.SECONDS);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Publication Kafka interrompue.", failure);
        } catch (ExecutionException | TimeoutException failure) {
            throw new IllegalStateException("Événement non confirmé par Kafka.", failure);
        }
        jdbc.sql("DELETE FROM transport_event_outbox WHERE sequence_number = :sequenceNumber")
                .param("sequenceNumber", event.sequenceNumber()).update();
        return true;
    }

    private record PendingEvent(long sequenceNumber, UUID eventKey, String payload) {}
}
