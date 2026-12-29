package tn.esprit.tsh.communication;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:communication;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.kafka.listener.auto-startup=false",
        "eureka.client.enabled=false"
})
class CommunicationApplicationTests {
    @Autowired
    private TransportEventsConsumer consumer;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void recordsAnEventOnlyOnceWhenKafkaRedeliversIt() {
        UUID eventId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        String event = requestEvent(eventId, requestId, "TRANSPORT_REQUEST_CREATED");

        consumer.receive(record(10, event));
        consumer.receive(record(11, event));

        assertThat(jdbc.queryForList("""
                SELECT request_id FROM communication_transport_events WHERE event_id = ?
                """, UUID.class, eventId)).containsExactly(requestId);
    }

    @Test
    void skipsInvalidAndUnknownMessagesAndRecordsTheNextEvent() {
        UUID eventId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();

        consumer.receive(record(20, requestEvent(eventId, requestId, "UNKNOWN_EVENT")));
        consumer.receive(record(21, "{"));
        consumer.receive(record(22, requestEvent(eventId, requestId, "TRANSPORT_BOOKING_CREATED")));

        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM communication_transport_events WHERE event_id = ?
                """, Integer.class, eventId)).isZero();

        consumer.receive(record(23, requestEvent(eventId, requestId, "TRANSPORT_REQUEST_UPDATED")));

        assertThat(jdbc.queryForObject("""
                SELECT event_type FROM communication_transport_events WHERE event_id = ?
                """, String.class, eventId)).isEqualTo("TRANSPORT_REQUEST_UPDATED");
    }

    private ConsumerRecord<String, String> record(long offset, String payload) {
        return new ConsumerRecord<>("transport-events", 0, offset, "request", payload);
    }

    private String requestEvent(UUID eventId, UUID requestId, String eventType) {
        return """
                {
                  "eventId": "%s",
                  "eventType": "%s",
                  "occurredAt": "2026-12-29T15:00:00Z",
                  "requestId": "%s"
                }
                """.formatted(eventId, eventType, requestId);
    }
}
