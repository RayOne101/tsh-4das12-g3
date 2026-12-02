package tn.esprit.tsh.transport.controller;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class TransportOrders {

    static final String REQUEST_VISIBLE_TO_TRANSPORTER = """
            ((own_profile.active AND r.status = 'OPEN' AND r.trip_date >= CURRENT_DATE
              AND (r.transporter_id IS NULL OR r.transporter_id = own_profile.id))
             OR r.transporter_id = own_profile.id
             OR EXISTS (SELECT 1 FROM transport_offers o
                        WHERE o.request_id = r.id AND o.transporter_id = own_profile.id))
            """;

    private static final String REQUESTS = """
            SELECT r.id, r.student_name, r.transporter_id, p.name AS transporter_name,
                   r.from_city, r.to_city, r.trip_date AS date, r.trip_time AS "time", r.volume_description, r.budget,
                   r.notes, r.status, r.revision, r.created_at, r.student_subject = :subject AS own
            FROM transport_requests r LEFT JOIN transporter_profiles p ON p.id = r.transporter_id
            """;
    private static final String OFFERS = """
            SELECT o.id, o.request_id, o.transporter_id, p.name AS transporter_name,
                   o.price, o.notes, o.status, o.created_at
            FROM transport_offers o JOIN transporter_profiles p ON p.id = o.transporter_id
            JOIN transport_requests r ON r.id = o.request_id
            """;
    private static final String BOOKINGS = """
            SELECT b.id, b.student_name, b.transporter_id, p.name AS transporter_name, b.offer_id,
                   b.from_city, b.to_city, b.trip_date AS date, b.trip_time AS "time", b.volume_description, b.notes,
                   b.status, b.created_at, b.student_subject = :subject AS own
            FROM transport_bookings b JOIN transporter_profiles p ON p.id = b.transporter_id
            """;

    private final JdbcClient jdbc;
    private final TransporterProfiles profiles;
    private final TransportSchedule schedule;

    TransportOrders(JdbcClient jdbc, TransporterProfiles profiles, TransportSchedule schedule) {
        this.jdbc = jdbc;
        this.profiles = profiles;
        this.schedule = schedule;
    }

    List<Request> requests(String subject) {
        return jdbc.sql(REQUESTS + """
                WHERE r.student_subject = :subject OR EXISTS (
                    SELECT 1 FROM transporter_profiles own_profile
                    WHERE own_profile.owner_subject = :subject AND
                """ + REQUEST_VISIBLE_TO_TRANSPORTER + """
                )
                ORDER BY r.created_at DESC, r.id
                """)
                .param("subject", subject)
                .query(Request.class).list();
    }

    @Transactional
    Request request(String subject, String name, TransportOrdersController.RequestInput input) {
        requireStudentWithoutProfile(subject);
        requireFutureDate(input.date());
        if (input.time() != null) {
            checkRequestSlot(input.transporterId(), input.date(), input.time());
        } else if (input.transporterId() != null) {
            lockTransporter(input.transporterId());
        }
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO transport_requests (id, student_subject, student_name, transporter_id,
                    from_city, to_city, trip_date, trip_time, volume_description, budget, notes)
                VALUES (:id, :subject, :name, :transporter, :fromCity, :toCity, :date, :time, :volume, :budget, :notes)
                """)
                .param("id", id).param("subject", subject).param("name", name)
                .param("transporter", input.transporterId())
                .param("fromCity", input.fromCity().strip()).param("toCity", input.toCity().strip())
                .param("date", input.date()).param("time", input.time(), Types.TIME)
                .param("volume", input.volumeDescription().strip())
                .param("budget", input.budget()).param("notes", normalizeNotes(input.notes()))
                .update();
        return findRequest(id, subject);
    }

    @Transactional
    Request updateRequest(String subject, UUID requestId, TransportOrdersController.RequestInput input) {
        requireStudentWithoutProfile(subject);
        var request = lockRequest(requestId);
        if (!subject.equals(request.studentSubject())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Cette demande est introuvable.");
        }
        requireOpen(request);
        requireRevision(request, input.requestRevision());
        requireFutureDate(input.date());
        if (input.time() != null) {
            checkRequestSlot(request.transporterId(), input.date(), input.time());
        }

        String fromCity = input.fromCity().strip();
        String toCity = input.toCity().strip();
        String volume = input.volumeDescription().strip();
        String notes = normalizeNotes(input.notes());
        if (fromCity.equals(request.fromCity()) && toCity.equals(request.toCity()) && input.date().equals(request.date())
                && Objects.equals(input.time(), request.time())
                && volume.equals(request.volumeDescription()) && sameAmount(input.budget(), request.budget())
                && Objects.equals(notes, request.notes())) {
            return findRequest(requestId, subject);
        }

        jdbc.sql("""
                UPDATE transport_requests SET from_city = :fromCity, to_city = :toCity, trip_date = :date, trip_time = :time,
                    volume_description = :volume, budget = :budget, notes = :notes, revision = revision + 1
                WHERE id = :id
                """)
                .param("id", requestId).param("fromCity", fromCity).param("toCity", toCity)
                .param("date", input.date()).param("time", input.time(), Types.TIME)
                .param("volume", volume).param("budget", input.budget()).param("notes", notes)
                .update();
        jdbc.sql("UPDATE transport_offers SET status = 'CLOSED' WHERE request_id = :id AND status = 'PENDING'")
                .param("id", requestId).update();
        return findRequest(requestId, subject);
    }

    @Transactional
    void deleteRequest(String subject, UUID requestId) {
        requireStudentWithoutProfile(subject);
        var request = lockRequest(requestId);
        if (!subject.equals(request.studentSubject())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Cette demande est introuvable.");
        }
        if (!"OPEN".equals(request.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette demande ne peut plus être supprimée.");
        }
        jdbc.sql("DELETE FROM transport_offers WHERE request_id = :id").param("id", requestId).update();
        jdbc.sql("DELETE FROM transport_requests WHERE id = :id").param("id", requestId).update();
    }

    List<Offer> offers(String subject) {
        return jdbc.sql(OFFERS + """
                WHERE p.owner_subject = :subject OR r.student_subject = :subject
                ORDER BY o.created_at DESC, o.id
                """)
                .param("subject", subject).query(Offer.class).list();
    }

    @Transactional
    Offer offer(String subject, UUID requestId, TransportOrdersController.OfferInput input) {
        if (profiles.findByOwner(subject).filter(TransporterProfiles.Profile::active).isEmpty()) {
            throw profileRequired();
        }
        // Lock requests before profiles in both the quote and acceptance transactions.
        var request = lockRequest(requestId);
        UUID transporterId = profiles.lockActiveIdByOwner(subject).orElseThrow(TransportOrders::profileRequired);
        if (subject.equals(request.studentSubject()) ||
                (request.transporterId() != null && !transporterId.equals(request.transporterId()))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Cette demande est introuvable.");
        }
        requireOpen(request);
        requireRevision(request, input.requestRevision());

        // The locked request serializes edits and new offers, including offers from the same transporter.
        boolean pending = jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM transport_offers
                    WHERE request_id = :request AND transporter_id = :transporter AND status = 'PENDING')
                """)
                .param("request", requestId).param("transporter", transporterId).query(Boolean.class).single();
        if (pending) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tu as déjà envoyé une offre pour cette demande.");
        }

        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO transport_offers (id, request_id, transporter_id, price, notes)
                VALUES (:id, :request, :transporter, :price, :notes)
                """)
                .param("id", id).param("request", requestId).param("transporter", transporterId)
                .param("price", input.price()).param("notes", normalizeNotes(input.notes())).update();
        return findOffer(id);
    }

    List<Booking> bookings(String subject) {
        return jdbc.sql(BOOKINGS + """
                WHERE b.student_subject = :subject OR p.owner_subject = :subject
                ORDER BY b.created_at DESC, b.id
                """)
                .param("subject", subject).query(Booking.class).list();
    }

    List<Booking> scheduleBookings(String subject, TransportSchedule.DateRange range) {
        return jdbc.sql(BOOKINGS + """
                WHERE p.owner_subject = :subject AND b.status = 'BOOKED' AND b.trip_date BETWEEN :from AND :to
                ORDER BY b.trip_date, b.trip_time, b.id
                """)
                .param("subject", subject).param("from", range.from()).param("to", range.to())
                .query(Booking.class).list();
    }

    void cancelBooking(String subject, UUID bookingId) {
        int updated = jdbc.sql("""
                UPDATE transport_bookings
                SET status = 'CANCELLED'
                WHERE id = :booking AND (student_subject = :subject OR transporter_id IN (
                    SELECT id FROM transporter_profiles WHERE owner_subject = :subject
                ))
                """)
                .param("booking", bookingId).param("subject", subject).update();
        if (updated == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Cette réservation est introuvable.");
        }
    }

    @Transactional
    Booking book(String subject, String name, TransportOrdersController.BookingInput input) {
        requireStudentWithoutProfile(subject);
        if (input.offerId() != null) {
            return acceptOffer(subject, input.offerId(), input.time());
        }
        if (input.transporterId() == null || blank(input.fromCity()) || blank(input.toCity())
                || input.date() == null || blank(input.volumeDescription())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Renseigne le transporteur, le trajet, la date et le volume.");
        }
        lockTransporter(input.transporterId());
        schedule.requireAvailable(input.transporterId(), input.date(), input.time());
        return insertBooking(subject, name, input.transporterId(), null, input.fromCity().strip(), input.toCity().strip(),
                input.date(), input.time(), input.volumeDescription().strip(), normalizeNotes(input.notes()));
    }

    private Booking acceptOffer(String subject, UUID offerId, LocalTime time) {
        UUID requestId = jdbc.sql("""
                SELECT r.id FROM transport_offers o JOIN transport_requests r ON r.id = o.request_id
                WHERE o.id = :offer AND r.student_subject = :subject
                """)
                .param("offer", offerId).param("subject", subject).query(UUID.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cette offre est introuvable."));
        var request = lockRequest(requestId);
        var existing = jdbc.sql(BOOKINGS + "WHERE b.offer_id = :offer AND b.student_subject = :subject")
                .param("offer", offerId).param("subject", subject).query(Booking.class).optional();
        if (existing.isPresent()) {
            var booking = existing.get();
            if ("CANCELLED".equals(booking.status())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette réservation a été annulée.");
            }
            if (!Objects.equals(booking.time(), time)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "La réservation existe déjà à une autre heure.");
            }
            return booking;
        }

        requireOpen(request);
        var offer = findOffer(offerId);
        if (!"PENDING".equals(offer.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce devis ne peut plus être accepté.");
        }
        lockTransporter(offer.transporterId());
        schedule.requireAvailable(offer.transporterId(), request.date(), time);
        jdbc.sql("UPDATE transport_requests SET status = 'BOOKED' WHERE id = :request")
                .param("request", requestId).update();
        jdbc.sql("""
                UPDATE transport_offers SET status = CASE WHEN id = :offer THEN 'ACCEPTED' ELSE 'CLOSED' END
                WHERE request_id = :request
                """)
                .param("offer", offerId).param("request", requestId).update();
        return insertBooking(subject, request.studentName(), offer.transporterId(), offerId,
                request.fromCity(), request.toCity(), request.date(), time, request.volumeDescription(), request.notes());
    }

    private Booking insertBooking(String subject, String name, UUID transporterId, UUID offerId,
                                  String fromCity, String toCity, LocalDate date, LocalTime time, String volume, String notes) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO transport_bookings (id, student_subject, student_name, transporter_id, offer_id,
                    from_city, to_city, trip_date, trip_time, volume_description, notes)
                VALUES (:id, :subject, :name, :transporter, :offer, :fromCity, :toCity, :date, :time, :volume, :notes)
                """)
                .param("id", id).param("subject", subject).param("name", name)
                .param("transporter", transporterId).param("offer", offerId)
                .param("fromCity", fromCity).param("toCity", toCity)
                .param("date", date).param("time", time).param("volume", volume).param("notes", notes).update();
        return jdbc.sql(BOOKINGS + "WHERE b.id = :id")
                .param("id", id).param("subject", subject).query(Booking.class).single();
    }

    private LockedRequest lockRequest(UUID id) {
        return jdbc.sql("""
                SELECT student_subject, student_name, transporter_id, status, from_city, to_city,
                       trip_date AS date, trip_time AS "time", volume_description, budget, notes, revision
                FROM transport_requests WHERE id = :id FOR UPDATE
                """)
                .param("id", id).query(LockedRequest.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cette demande est introuvable."));
    }

    private Request findRequest(UUID id, String subject) {
        return jdbc.sql(REQUESTS + "WHERE r.id = :id")
                .param("id", id).param("subject", subject).query(Request.class).single();
    }

    private Offer findOffer(UUID id) {
        return jdbc.sql(OFFERS + "WHERE o.id = :id")
                .param("id", id).query(Offer.class).single();
    }

    private void lockTransporter(UUID id) {
        profiles.lockActiveId(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Ce profil transporteur est indisponible."));
    }

    private void checkRequestSlot(UUID transporterId, LocalDate date, LocalTime time) {
        if (transporterId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choisis un transporteur pour indiquer une heure.");
        }
        lockTransporter(transporterId);
        schedule.requireAvailable(transporterId, date, time);
    }

    private static ResponseStatusException profileRequired() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Un profil transporteur actif est requis.");
    }

    private void requireStudentWithoutProfile(String subject) {
        if (profiles.findByOwner(subject).isPresent()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cette action est réservée aux comptes étudiants.");
        }
    }

    private static void requireOpen(LockedRequest request) {
        if (!"OPEN".equals(request.status()) || request.date().isBefore(TransportSchedule.today())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette demande n’est plus ouverte.");
        }
    }

    private static void requireFutureDate(LocalDate date) {
        if (date.isBefore(TransportSchedule.today())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choisis une date à partir d’aujourd’hui.");
        }
    }

    private static void requireRevision(LockedRequest request, Integer expected) {
        if (expected != null && request.revision() != expected) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette demande a changé. Recharge-la avant de continuer.");
        }
    }

    private static boolean sameAmount(BigDecimal first, BigDecimal second) {
        return first == null || second == null ? first == second : first.compareTo(second) == 0;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String normalizeNotes(String notes) {
        return blank(notes) ? null : notes.strip();
    }

    record Request(UUID id, String studentName, UUID transporterId, String transporterName, String fromCity,
                   String toCity, LocalDate date, @JsonFormat(pattern = TransportSchedule.TIME_FORMAT) LocalTime time,
                   String volumeDescription, BigDecimal budget, String notes,
                   String status, int revision, OffsetDateTime createdAt, boolean own) {}

    record Offer(UUID id, UUID requestId, UUID transporterId, String transporterName, BigDecimal price,
                 String notes, String status, OffsetDateTime createdAt) {}

    record Booking(UUID id, String studentName, UUID transporterId, String transporterName, UUID offerId,
                   String fromCity, String toCity, LocalDate date,
                   @JsonFormat(pattern = TransportSchedule.TIME_FORMAT) LocalTime time, String volumeDescription, String notes,
                   String status, OffsetDateTime createdAt, boolean own) {}

    private record LockedRequest(String studentSubject, String studentName, UUID transporterId, String status,
                                 String fromCity, String toCity, LocalDate date, LocalTime time, String volumeDescription,
                                  BigDecimal budget, String notes, int revision) {}
}
