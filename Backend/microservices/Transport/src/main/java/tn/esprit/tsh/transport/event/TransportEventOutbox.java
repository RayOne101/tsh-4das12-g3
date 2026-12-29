package tn.esprit.tsh.transport.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransportEventOutbox {
    private final JdbcClient jdbc;
    private final ObjectMapper json;

    public TransportEventOutbox(JdbcClient jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(EventType eventType, UUID requestId, UUID offerId, UUID bookingId, UUID transporterId) {
        UUID eventKey = requestId != null ? requestId : bookingId;
        var event = new Event(UUID.randomUUID(), eventType, Instant.now().toString(),
                requestId, offerId, bookingId, transporterId);
        try {
            jdbc.sql("""
                    INSERT INTO transport_event_outbox (event_key, payload)
                    VALUES (:eventKey, :payload)
                    """)
                    .param("eventKey", eventKey)
                    .param("payload", json.writeValueAsString(event))
                    .update();
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("Impossible de sérialiser l'événement Transport.", failure);
        }
    }

    public enum EventType {
        TRANSPORT_REQUEST_CREATED,
        TRANSPORT_REQUEST_UPDATED,
        TRANSPORT_REQUEST_DELETED,
        TRANSPORT_OFFER_CREATED,
        TRANSPORT_BOOKING_CREATED,
        TRANSPORT_BOOKING_CANCELLED
    }

    private record Event(UUID eventId, EventType eventType, String occurredAt,
                         UUID requestId, UUID offerId, UUID bookingId, UUID transporterId) {}
}
