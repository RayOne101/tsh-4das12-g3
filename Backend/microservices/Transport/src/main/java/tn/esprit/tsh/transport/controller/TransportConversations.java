package tn.esprit.tsh.transport.controller;

import java.time.OffsetDateTime;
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
    private static final String SUMMARIES = """
            SELECT c.id, CASE WHEN c.student_subject = :subject THEN p.name ELSE c.student_name END AS name,
                   m.text AS last_message, m.created_at AS last_at
            """ + CONVERSATIONS + """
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
    Message send(String subject, UUID conversation, String text) {
        requireParticipant(subject, conversation);
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO transport_messages (id, conversation_id, sender_subject, text)
                VALUES (:id, :conversation, :subject, :text)
                """)
                .param("id", id).param("conversation", conversation)
                .param("subject", subject).param("text", text.strip()).update();
        return jdbc.sql(MESSAGES + "AND id = :id")
                .param("subject", subject).param("conversation", conversation).param("id", id)
                .query(Message.class).single();
    }

    private Pair forProfile(String subject, String studentName, UUID id) {
        UUID transporter = jdbc.sql("""
                SELECT id FROM transporter_profiles
                WHERE id = :id AND active
                  AND NOT EXISTS (SELECT 1 FROM transporter_profiles WHERE owner_subject = :subject)
                """)
                .param("id", id).param("subject", subject).query(UUID.class).optional()
                .orElseThrow(TransportConversations::missingContact);
        return new Pair(subject, studentName, transporter);
    }

    private Pair forRequest(String subject, UUID id) {
        return contact("""
                SELECT r.student_subject, r.student_name, own_profile.id AS transporter_id
                FROM transport_requests r JOIN transporter_profiles own_profile ON
                    (r.student_subject = :subject AND own_profile.id = r.transporter_id)
                    OR (r.student_subject <> :subject AND own_profile.owner_subject = :subject AND
                """ + TransportOrders.REQUEST_VISIBLE_TO_TRANSPORTER + """
                    )
                WHERE r.id = :id AND r.student_subject <> own_profile.owner_subject
                """, subject, id);
    }

    private Pair forQuote(String subject, UUID id) {
        return contact("""
                SELECT r.student_subject, r.student_name, o.transporter_id
                FROM transport_offers o JOIN transport_requests r ON r.id = o.request_id
                JOIN transporter_profiles p ON p.id = o.transporter_id
                WHERE o.id = :id AND (r.student_subject = :subject OR p.owner_subject = :subject)
                  AND r.student_subject <> p.owner_subject
                """, subject, id);
    }

    private Pair forReservation(String subject, UUID id) {
        return contact("""
                SELECT b.student_subject, b.student_name, b.transporter_id
                FROM transport_bookings b JOIN transporter_profiles p ON p.id = b.transporter_id
                WHERE b.id = :id AND (b.student_subject = :subject OR p.owner_subject = :subject)
                  AND b.student_subject <> p.owner_subject
                """, subject, id);
    }

    private Pair contact(String query, String subject, UUID id) {
        return jdbc.sql(query).param("subject", subject).param("id", id).query(Pair.class).optional()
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

    record Summary(UUID id, String name, String lastMessage, OffsetDateTime lastAt) {}

    record Message(UUID id, String text, OffsetDateTime createdAt, boolean mine) {}

    private record Pair(String studentSubject, String studentName, UUID transporterId) {}
}
