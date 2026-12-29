package tn.esprit.tsh.communication;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class TransportEventsConsumer {
    private static final Logger LOG = LoggerFactory.getLogger(TransportEventsConsumer.class);
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbc;

    TransportEventsConsumer(ObjectMapper objectMapper, JdbcTemplate jdbc) {
        this.objectMapper = objectMapper;
        this.jdbc = jdbc;
    }

    @KafkaListener(topics = "${tsh.kafka.transport-topic}")
    void receive(ConsumerRecord<String, String> message) {
        if (message.value() == null) {
            ignore(message);
            return;
        }

        TransportEvent event;
        try {
            event = objectMapper.readValue(message.value(), TransportEvent.class);
        } catch (JsonProcessingException invalidEvent) {
            ignore(message);
            return;
        }
        if (event == null || !event.isValid()) {
            ignore(message);
            return;
        }

        int inserted = jdbc.update("""
                INSERT INTO communication_transport_events
                    (event_id, event_type, occurred_at, request_id, offer_id, booking_id, transporter_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT DO NOTHING
                """, event.eventId(), event.eventType().name(), event.occurredAt().atOffset(ZoneOffset.UTC),
                event.requestId(), event.offerId(), event.bookingId(), event.transporterId());
        if (inserted == 1) {
            LOG.info("Événement Transport enregistré {} ({})", event.eventId(), event.eventType());
        }
    }

    private void ignore(ConsumerRecord<String, String> message) {
        LOG.warn("Événement Transport invalide ou inconnu ignoré (topic {}, partition {}, offset {})",
                message.topic(), message.partition(), message.offset());
    }

    private enum EventType {
        TRANSPORT_REQUEST_CREATED,
        TRANSPORT_REQUEST_UPDATED,
        TRANSPORT_REQUEST_DELETED,
        TRANSPORT_OFFER_CREATED,
        TRANSPORT_BOOKING_CREATED,
        TRANSPORT_BOOKING_CANCELLED
    }

    private record TransportEvent(UUID eventId, EventType eventType, Instant occurredAt, UUID requestId,
                                  UUID offerId, UUID bookingId, UUID transporterId) {
        boolean isValid() {
            if (eventId == null || eventType == null || occurredAt == null) {
                return false;
            }
            return switch (eventType) {
                case TRANSPORT_REQUEST_CREATED, TRANSPORT_REQUEST_UPDATED, TRANSPORT_REQUEST_DELETED ->
                        requestId != null;
                case TRANSPORT_OFFER_CREATED -> requestId != null && offerId != null && transporterId != null;
                case TRANSPORT_BOOKING_CREATED, TRANSPORT_BOOKING_CANCELLED -> bookingId != null && transporterId != null;
            };
        }
    }
}
