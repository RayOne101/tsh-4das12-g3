package tn.esprit.tsh.transport.controller;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class TransportConversations {

    private static final String CONVERSATIONS = """
            FROM transport_conversations c JOIN transporter_profiles p ON p.id = c.transporter_id
            """;
    private static final String MEMBERSHIP = """
            WHERE (c.student_subject = :subject OR p.owner_subject = :subject)
            """;
    private static final String READ_MARKER = """
            LEFT JOIN transport_conversation_reads r ON r.conversation_id = c.id AND r.reader_subject = :subject
            """;
    private static final String UNREAD_MESSAGE = """
            u.sender_subject <> :subject AND (r.last_read_message_id IS NULL OR u.created_at > r.last_read_at
                OR (u.created_at = r.last_read_at AND u.id > r.last_read_message_id))
            """;
    private static final String SUMMARIES = """
            SELECT c.id, CASE WHEN c.student_subject = :subject THEN p.name ELSE c.student_name END AS name,
                   m.text AS last_message, m.created_at AS last_at,
                   (SELECT COUNT(*) FROM transport_messages u WHERE u.conversation_id = c.id AND
            """ + UNREAD_MESSAGE + """
                   ) AS unread
            """ + CONVERSATIONS + READ_MARKER + """
            LEFT JOIN transport_messages m ON m.id = (
                SELECT latest.id FROM transport_messages latest
                WHERE latest.conversation_id = c.id
                ORDER BY latest.created_at DESC, latest.id DESC LIMIT 1
            )
            """ + MEMBERSHIP;
    private static final String MESSAGES = """
            SELECT id, text, created_at, sender_subject = :subject AS mine
            FROM transport_messages WHERE conversation_id = :conversation
            """;

    private final JdbcClient jdbc;

    TransportConversations(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<Summary> list(String subject) {
        return jdbc.sql(SUMMARIES + "ORDER BY last_at DESC NULLS LAST, c.created_at DESC, c.id")
                .param("subject", subject).query(Summary.class).list();
    }

    long unreadCount(String subject) {
        return jdbc.sql("SELECT COUNT(*) " + CONVERSATIONS + """
                JOIN transport_messages u ON u.conversation_id = c.id
                """ + READ_MARKER + MEMBERSHIP + "AND " + UNREAD_MESSAGE)
                .param("subject", subject).query(Long.class).single();
    }

    @Transactional
    Summary open(String subject, String studentName, TransportConversationsController.OpenInput input) {
        var pair = switch (input.kind()) {
            case "transporter" -> forProfile(subject, studentName, input.id());
            case "request" -> forRequest(subject, input.id());
            case "quote" -> forQuote(subject, input.id());
            case "reservation" -> forReservation(subject, input.id());
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ce type de contact est inconnu.");
        };

        jdbc.sql("""
                INSERT INTO transport_conversations (id, student_subject, student_name, transporter_id)
                VALUES (:id, :student, :name, :transporter) ON CONFLICT DO NOTHING
                """)
                .param("id", UUID.randomUUID()).param("name", pair.studentName())
                .param("student", pair.studentSubject()).param("transporter", pair.transporterId()).update();

        return jdbc.sql(SUMMARIES + "AND c.student_subject = :student AND c.transporter_id = :transporter")
                .param("subject", subject).param("student", pair.studentSubject())
                .param("transporter", pair.transporterId()).query(Summary.class).single();
    }

    List<Message> messages(String subject, UUID conversation) {
        requireParticipant(subject, conversation);
        return jdbc.sql(MESSAGES + "ORDER BY created_at, id")
                .param("subject", subject).param("conversation", conversation).query(Message.class).list();
    }

    @Transactional
    void markRead(String subject, UUID conversation, UUID message) {
        requireParticipant(subject, conversation);
        OffsetDateTime readAt = jdbc.sql("""
                SELECT created_at FROM transport_messages WHERE id = :message AND conversation_id = :conversation
                """).param("message", message).param("conversation", conversation).query(OffsetDateTime.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ce message est introuvable."));

        int inserted = jdbc.sql("""
                INSERT INTO transport_conversation_reads (conversation_id, reader_subject, last_read_at, last_read_message_id)
                VALUES (:conversation, :subject, :readAt, :message) ON CONFLICT DO NOTHING
                """).param("conversation", conversation).param("subject", subject)
                .param("readAt", readAt).param("message", message).update();
        if (inserted == 0) {
            jdbc.sql("""
                    UPDATE transport_conversation_reads SET last_read_at = :readAt, last_read_message_id = :message
                    WHERE conversation_id = :conversation AND reader_subject = :subject
                    AND (last_read_at < :readAt OR (last_read_at = :readAt AND last_read_message_id < :message))
                    """).param("conversation", conversation).param("subject", subject)
                    .param("readAt", readAt).param("message", message).update();
        }
    }

    @Transactional
    Message send(String subject, UUID conversation, String text) {
        requireParticipant(subject, conversation);
        String content = TransportText.stripWhitespace(text);
        if (content.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le message est vide.");
        }
        UUID id = UUID.randomUUID();
        OffsetDateTime createdAt = nextMessageTime(conversation);
        jdbc.sql("""
                INSERT INTO transport_messages (id, conversation_id, sender_subject, text, created_at)
                VALUES (:id, :conversation, :subject, :text, :createdAt)
                """)
                .param("id", id).param("conversation", conversation)
                .param("subject", subject).param("text", content).param("createdAt", createdAt).update();
        return jdbc.sql(MESSAGES + "AND id = :id")
                .param("subject", subject).param("conversation", conversation).param("id", id)
                .query(Message.class).single();
    }

    private OffsetDateTime nextMessageTime(UUID conversation) {
        // A message committed after the current read marker must sort after it.
        jdbc.sql("SELECT id FROM transport_conversations WHERE id = :id FOR UPDATE")
                .param("id", conversation).query(UUID.class).single();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        return jdbc.sql("""
                SELECT created_at FROM transport_messages WHERE conversation_id = :id
                ORDER BY created_at DESC, id DESC LIMIT 1
                """).param("id", conversation).query(OffsetDateTime.class).optional()
                .filter(last -> !now.isAfter(last)).map(last -> last.plus(1, ChronoUnit.MICROS)).orElse(now);
    }

    private Pair forProfile(String subject, String studentName, UUID id) {
        String transporterOwner = jdbc.sql("SELECT owner_subject FROM transporter_profiles WHERE id = :id AND active")
                .param("id", id).query(String.class).optional()
                .orElseThrow(TransportConversations::missingContact);
        if (subject.equals(transporterOwner)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tu ne peux pas contacter ton propre profil transporteur.");
        }
        return new Pair(subject, studentName, id);
    }

    private Pair forRequest(String subject, UUID id) {
        return contact(jdbc.sql("""
                SELECT r.student_subject, r.student_name, own_profile.id AS transporter_id
                FROM transport_requests r JOIN transporter_profiles own_profile ON
                    (r.student_subject = :subject AND own_profile.id = r.transporter_id)
                    OR (r.student_subject <> :subject AND own_profile.owner_subject = :subject AND
                """ + TransportOrders.REQUEST_VISIBLE_TO_TRANSPORTER + """
                    )
                WHERE r.id = :id AND r.student_subject <> own_profile.owner_subject
                """).param("today", TransportSchedule.today()), subject, id);
    }

    private Pair forQuote(String subject, UUID id) {
        return contact(jdbc.sql("""
                SELECT r.student_subject, r.student_name, o.transporter_id
                FROM transport_offers o JOIN transport_requests r ON r.id = o.request_id
                JOIN transporter_profiles p ON p.id = o.transporter_id
                WHERE o.id = :id AND (r.student_subject = :subject OR p.owner_subject = :subject)
                  AND r.student_subject <> p.owner_subject
                """), subject, id);
    }

    private Pair forReservation(String subject, UUID id) {
        return contact(jdbc.sql("""
                SELECT b.student_subject, b.student_name, b.transporter_id
                FROM transport_bookings b JOIN transporter_profiles p ON p.id = b.transporter_id
                WHERE b.id = :id AND (b.student_subject = :subject OR p.owner_subject = :subject)
                  AND b.student_subject <> p.owner_subject
                """), subject, id);
    }

    private Pair contact(JdbcClient.StatementSpec query, String subject, UUID id) {
        return query.param("subject", subject).param("id", id).query(Pair.class).optional()
                .orElseThrow(TransportConversations::missingContact);
    }

    private void requireParticipant(String subject, UUID id) {
        if (!jdbc.sql("SELECT EXISTS (SELECT 1 " + CONVERSATIONS + MEMBERSHIP + "AND c.id = :id)")
                .param("subject", subject).param("id", id).query(Boolean.class).single()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Cette conversation est introuvable.");
        }
    }

    private static ResponseStatusException missingContact() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Ce contact est indisponible.");
    }

    record Summary(UUID id, String name, String lastMessage, OffsetDateTime lastAt, long unread) {}

    record Message(UUID id, String text, OffsetDateTime createdAt, boolean mine) {}

    private record Pair(String studentSubject, String studentName, UUID transporterId) {}
}
