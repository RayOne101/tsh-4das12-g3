package tn.esprit.tsh.transport.controller;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class TransportNotifications {
    private static final String INSERT_EVENT = """
            INSERT INTO transport_notifications (id, recipient_subject, event_type, target_id, source_id, actor_name)
            """;

    private final JdbcClient jdbc;

    TransportNotifications(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void recordBooking(UUID bookingId) {
        jdbc.sql(INSERT_EVENT + """
                SELECT :id, p.owner_subject, 'NEW_BOOKING', b.id, b.id, b.student_name
                FROM transport_bookings b JOIN transporter_profiles p ON p.id = b.transporter_id
                WHERE b.id = :source
                ON CONFLICT DO NOTHING
                """)
                .param("id", UUID.randomUUID()).param("source", bookingId).update();
    }

    void recordQuote(UUID offerId) {
        jdbc.sql(INSERT_EVENT + """
                SELECT :id, r.student_subject, 'NEW_QUOTE', r.id, o.id, p.name
                FROM transport_offers o JOIN transport_requests r ON r.id = o.request_id
                JOIN transporter_profiles p ON p.id = o.transporter_id
                WHERE o.id = :source
                ON CONFLICT DO NOTHING
                """)
                .param("id", UUID.randomUUID()).param("source", offerId).update();
    }

    Inbox inbox(String subject) {
        var items = jdbc.sql("""
                SELECT id, event_type AS type, target_id, actor_name, created_at, read_at IS NOT NULL AS "read",
                       (SELECT COUNT(*) FROM transport_notifications
                        WHERE recipient_subject = :subject AND read_at IS NULL) AS unread_count
                FROM transport_notifications
                WHERE recipient_subject = :subject
                ORDER BY created_at DESC, id DESC
                LIMIT 30
                """)
                .param("subject", subject).query(Notification.class).list();
        long unreadCount = items.isEmpty() ? 0 : items.get(0).unreadCount();
        return new Inbox(unreadCount, items);
    }

    void markRead(String subject, UUID id) {
        int updated = jdbc.sql("""
                UPDATE transport_notifications SET read_at = COALESCE(read_at, CURRENT_TIMESTAMP)
                WHERE id = :id AND recipient_subject = :subject
                """)
                .param("id", id).param("subject", subject).update();
        if (updated == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Cette notification est introuvable.");
        }
    }

    void markAllRead(String subject) {
        jdbc.sql("""
                UPDATE transport_notifications SET read_at = CURRENT_TIMESTAMP
                WHERE recipient_subject = :subject AND read_at IS NULL
                """)
                .param("subject", subject).update();
    }

    record Inbox(long unreadCount, List<Notification> notifications) {}

    record Notification(UUID id, String type, UUID targetId, String actorName, OffsetDateTime createdAt,
                        boolean read, @JsonIgnore long unreadCount) {}
}
