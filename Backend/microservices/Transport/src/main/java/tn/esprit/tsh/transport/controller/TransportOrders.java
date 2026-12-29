package tn.esprit.tsh.transport.controller;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.transport.event.TransportEventOutbox;
import tn.esprit.tsh.transport.event.TransportEventOutbox.EventType;

@Service
class TransportOrders {

    static final String REQUEST_VISIBLE_TO_TRANSPORTER = """
            ((own_profile.active AND r.status = 'OPEN' AND r.trip_date >= :today
              AND (r.transporter_id IS NULL OR r.transporter_id = own_profile.id))
             OR r.transporter_id = own_profile.id
             OR EXISTS (SELECT 1 FROM transport_offers o
                        WHERE o.request_id = r.id AND o.transporter_id = own_profile.id))
            """;

    private static final String REQUESTS = """
            SELECT r.id, r.student_name, r.transporter_id, p.name AS transporter_name,
                   r.from_city, r.to_city, r.trip_date AS date, r.trip_time AS "time", r.volume_description, r.budget,
                   r.notes, r.status, r.revision, r.created_at, r.student_subject = :subject AS own,
                   CASE WHEN r.student_subject = :subject OR p.owner_subject = :subject THEN r.google_maps_url END
                       AS google_maps_url,
                   CASE WHEN r.student_subject = :subject OR p.owner_subject = :subject THEN r.furniture_photos_data
                        ELSE '' END AS furniture_photos_data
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
                   b.status, b.created_at, b.student_subject = :subject AS own, b.google_maps_url, b.furniture_photos_data,
                   b.payment_method, b.payment_status, b.amount
            FROM transport_bookings b JOIN transporter_profiles p ON p.id = b.transporter_id
            """;

    private final JdbcClient jdbc;
    private final TransporterProfiles profiles;
    private final TransportSchedule schedule;
    private final TransportNotifications notifications;
    private final TransportEventOutbox events;

    TransportOrders(JdbcClient jdbc, TransporterProfiles profiles, TransportSchedule schedule,
                    TransportNotifications notifications, TransportEventOutbox events) {
        this.jdbc = jdbc;
        this.profiles = profiles;
        this.schedule = schedule;
        this.notifications = notifications;
        this.events = events;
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
                .param("subject", subject).param("today", TransportSchedule.today())
                .query(Request.class).list();
    }

    @Transactional
    Request request(String subject, String name, TransportOrdersController.RequestInput input) {
        requireStudentWithoutProfile(subject);
        requireFutureDate(input.date());
        String fromCity = requireMoveText(input.fromCity());
        String toCity = requireMoveText(input.toCity());
        String volume = requireMoveText(input.volumeDescription());
        var attachments = TransportMoveAttachments.from(input.googleMapsUrl(), input.furniturePhotos());
        if (input.time() != null) {
            checkRequestSlot(input.transporterId(), input.date(), input.time());
        } else if (input.transporterId() != null) {
            lockTransporter(input.transporterId());
        }
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO transport_requests (id, student_subject, student_name, transporter_id,
                    from_city, to_city, trip_date, trip_time, volume_description, budget, notes,
                    google_maps_url, furniture_photos_data)
                VALUES (:id, :subject, :name, :transporter, :fromCity, :toCity, :date, :time, :volume, :budget,
                    :notes, :googleMapsUrl, :furniturePhotosData)
                """)
                .param("id", id).param("subject", subject).param("name", name)
                .param("transporter", input.transporterId())
                .param("fromCity", fromCity).param("toCity", toCity)
                .param("date", input.date()).param("time", input.time(), Types.TIME)
                .param("volume", volume)
                .param("budget", input.budget()).param("notes", normalizeText(input.notes()))
                .param("googleMapsUrl", attachments.googleMapsUrl()).param("furniturePhotosData", attachments.furniturePhotosData())
                .update();
        events.record(EventType.TRANSPORT_REQUEST_CREATED, id, null, null, input.transporterId());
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
        requireNoCheckout(requestId);
        requireRevision(request, input.requestRevision());
        requireFutureDate(input.date());

        String fromCity = requireMoveText(input.fromCity());
        String toCity = requireMoveText(input.toCity());
        String volume = requireMoveText(input.volumeDescription());
        String notes = normalizeText(input.notes());
        var attachments = request.attachments().withChanges(input.googleMapsUrl(), input.furniturePhotos());
        if (fromCity.equals(request.fromCity()) && toCity.equals(request.toCity()) && input.date().equals(request.date())
                && Objects.equals(input.time(), request.time())
                && volume.equals(request.volumeDescription()) && sameAmount(input.budget(), request.budget())
                && Objects.equals(notes, request.notes()) && attachments.equals(request.attachments())) {
            return findRequest(requestId, subject);
        }
        if (input.time() != null) {
            checkRequestSlot(request.transporterId(), input.date(), input.time());
        }

        jdbc.sql("""
                UPDATE transport_requests SET from_city = :fromCity, to_city = :toCity, trip_date = :date, trip_time = :time,
                    volume_description = :volume, budget = :budget, notes = :notes, revision = revision + 1,
                    google_maps_url = :googleMapsUrl, furniture_photos_data = :furniturePhotosData
                WHERE id = :id
                """)
                .param("id", requestId).param("fromCity", fromCity).param("toCity", toCity)
                .param("date", input.date()).param("time", input.time(), Types.TIME)
                .param("volume", volume).param("budget", input.budget()).param("notes", notes)
                .param("googleMapsUrl", attachments.googleMapsUrl()).param("furniturePhotosData", attachments.furniturePhotosData())
                .update();
        jdbc.sql("UPDATE transport_offers SET status = 'CLOSED' WHERE request_id = :id AND status = 'PENDING'")
                .param("id", requestId).update();
        events.record(EventType.TRANSPORT_REQUEST_UPDATED, requestId, null, null, request.transporterId());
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
        requireNoCheckout(requestId);
        jdbc.sql("DELETE FROM transport_offers WHERE request_id = :id").param("id", requestId).update();
        jdbc.sql("DELETE FROM transport_requests WHERE id = :id").param("id", requestId).update();
        events.record(EventType.TRANSPORT_REQUEST_DELETED, requestId, null, null, request.transporterId());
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
                .param("price", input.price()).param("notes", normalizeText(input.notes())).update();
        notifications.recordQuote(id);
        events.record(EventType.TRANSPORT_OFFER_CREATED, requestId, id, null, transporterId);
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

    @Transactional
    void cancelBooking(String subject, UUID bookingId) {
        int updated = jdbc.sql("""
                UPDATE transport_bookings
                SET status = 'CANCELLED'
                WHERE id = :booking AND (payment_method IS NULL OR payment_method <> 'STRIPE')
                  AND status <> 'CANCELLED'
                  AND (student_subject = :subject OR transporter_id IN (
                    SELECT id FROM transporter_profiles WHERE owner_subject = :subject
                ))
                """)
                .param("booking", bookingId).param("subject", subject).update();
        var booking = jdbc.sql("""
                SELECT b.payment_method, b.transporter_id, b.offer_id, o.request_id
                FROM transport_bookings b JOIN transporter_profiles p ON p.id = b.transporter_id
                LEFT JOIN transport_offers o ON o.id = b.offer_id
                WHERE b.id = :booking AND (b.student_subject = :subject OR p.owner_subject = :subject)
                """).param("booking", bookingId).param("subject", subject).query(CancelledBooking.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cette réservation est introuvable."));
        if ("STRIPE".equals(booking.paymentMethod())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cette réservation a été payée en ligne. Contacte l’assistance pour demander son annulation.");
        }
        if (updated != 0) {
            events.record(EventType.TRANSPORT_BOOKING_CANCELLED, booking.requestId(), booking.offerId(),
                    bookingId, booking.transporterId());
        }
    }

    @Transactional
    Booking book(String subject, String name, TransportOrdersController.BookingInput input) {
        if (input.checkoutId() != null || input.method() == TransportPayments.Method.STRIPE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Utilise le paiement transport pour cette réservation.");
        }
        if (input.offerId() != null) {
            UUID requestId = requireOfferOwner(subject, input.offerId());
            var request = lockRequest(requestId);
            var existing = existingOfferBooking(subject, input);
            if (existing.isPresent()) return existing.get();
            return completeBooking(subject, prepareOffer(subject, input, requestId, request), TransportPayments.Method.CASH);
        }
        return completeBooking(subject, prepareBooking(subject, name, input), TransportPayments.Method.CASH);
    }

    PreparedBooking prepareBooking(String subject, String name, TransportOrdersController.BookingInput input) {
        if (input.offerId() != null) {
            UUID requestId = requireOfferOwner(subject, input.offerId());
            return prepareOffer(subject, input, requestId, lockRequest(requestId));
        }
        if (input.transporterId() == null || input.date() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Renseigne le transporteur, le trajet, la date et le volume.");
        }
        String fromCity = requireMoveText(input.fromCity());
        String toCity = requireMoveText(input.toCity());
        String volume = requireMoveText(input.volumeDescription());
        var attachments = TransportMoveAttachments.from(input.googleMapsUrl(), input.furniturePhotos());
        var profile = lockBookableTransporter(input.transporterId(), subject);
        schedule.requireAvailable(input.transporterId(), input.date(), input.time());
        return new PreparedBooking(name, input.transporterId(), null, null, fromCity, toCity,
                input.date(), input.time(), volume, normalizeText(input.notes()), attachments, profile.baseRate());
    }

    private UUID requireOfferOwner(String subject, UUID offerId) {
        return jdbc.sql("""
                SELECT r.id FROM transport_offers o JOIN transport_requests r ON r.id = o.request_id
                WHERE o.id = :offer AND r.student_subject = :subject
                """)
                .param("offer", offerId).param("subject", subject).query(UUID.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cette offre est introuvable."));
    }

    private Optional<Booking> existingOfferBooking(String subject, TransportOrdersController.BookingInput input) {
        var existing = jdbc.sql(BOOKINGS + "WHERE b.offer_id = :offer AND b.student_subject = :subject")
                .param("offer", input.offerId()).param("subject", subject).query(Booking.class).optional();
        if (existing.isPresent()) {
            var booking = existing.get();
            if ("CANCELLED".equals(booking.status())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette réservation a été annulée.");
            }
            if (!Objects.equals(booking.time(), input.time())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "La réservation existe déjà à une autre heure.");
            }
            var storedAttachments = new TransportMoveAttachments(booking.googleMapsUrl(), booking.furniturePhotosData());
            if (!storedAttachments.equals(storedAttachments.withChanges(input.googleMapsUrl(), input.furniturePhotos()))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "La réservation existe déjà avec d’autres informations.");
            }
        }
        return existing;
    }

    private PreparedBooking prepareOffer(String subject, TransportOrdersController.BookingInput input, UUID requestId,
                                         LockedRequest request) {
        requireOpen(request);
        requireNoCheckout(requestId);
        var offer = findOffer(input.offerId());
        if (!"PENDING".equals(offer.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce devis ne peut plus être accepté.");
        }
        lockBookableTransporter(offer.transporterId(), subject);
        schedule.requireAvailable(offer.transporterId(), request.date(), input.time());
        var attachments = request.attachments().withChanges(input.googleMapsUrl(), input.furniturePhotos());
        return new PreparedBooking(request.studentName(), offer.transporterId(), requestId, offer.id(),
                request.fromCity(), request.toCity(), request.date(), input.time(), request.volumeDescription(),
                request.notes(), attachments, offer.price());
    }

    private TransporterProfiles.Profile lockBookableTransporter(UUID transporterId, String subject) {
        lockTransporter(transporterId);
        if (profiles.findByOwner(subject).filter(profile -> transporterId.equals(profile.id())).isPresent()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tu ne peux pas réserver ton propre transport.");
        }
        return profiles.findActive(transporterId).orElseThrow();
    }

    Booking completeHeldBooking(String subject, PreparedBooking booking) {
        if (booking.requestId() != null) {
            lockRequest(booking.requestId());
        }
        jdbc.sql("SELECT id FROM transporter_profiles WHERE id = :id FOR UPDATE")
                .param("id", booking.transporterId()).query(UUID.class).single();
        return completeBooking(subject, booking, TransportPayments.Method.STRIPE);
    }

    Booking completeBooking(String subject, PreparedBooking booking, TransportPayments.Method method) {
        if (booking.requestId() != null) {
            jdbc.sql("UPDATE transport_requests SET status = 'BOOKED' WHERE id = :request")
                    .param("request", booking.requestId()).update();
            jdbc.sql("""
                    UPDATE transport_offers SET status = CASE WHEN id = :offer THEN 'ACCEPTED' ELSE 'CLOSED' END
                    WHERE request_id = :request
                    """).param("offer", booking.offerId()).param("request", booking.requestId()).update();
        }
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO transport_bookings (id, student_subject, student_name, transporter_id, offer_id,
                    from_city, to_city, trip_date, trip_time, volume_description, notes, google_maps_url, furniture_photos_data,
                    payment_method, payment_status, amount)
                VALUES (:id, :subject, :name, :transporter, :offer, :fromCity, :toCity, :date, :time, :volume, :notes,
                    :googleMapsUrl, :furniturePhotosData, :paymentMethod, :paymentStatus, :amount)
                """)
                .param("id", id).param("subject", subject).param("name", booking.customerName())
                .param("transporter", booking.transporterId()).param("offer", booking.offerId())
                .param("fromCity", booking.fromCity()).param("toCity", booking.toCity())
                .param("date", booking.date()).param("time", booking.time(), Types.TIME)
                .param("volume", booking.volume()).param("notes", booking.notes())
                .param("googleMapsUrl", booking.attachments().googleMapsUrl())
                .param("furniturePhotosData", booking.attachments().furniturePhotosData())
                .param("amount", booking.amount()).param("paymentMethod", method.name())
                .param("paymentStatus", method == TransportPayments.Method.CASH ? "CASH_DUE" : "PAID")
                .update();
        notifications.recordBooking(id);
        events.record(EventType.TRANSPORT_BOOKING_CREATED, booking.requestId(), booking.offerId(),
                id, booking.transporterId());
        return jdbc.sql(BOOKINGS + "WHERE b.id = :id")
                .param("id", id).param("subject", subject).query(Booking.class).single();
    }

    private void requireNoCheckout(UUID requestId) {
        boolean pending = jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM transport_checkouts WHERE request_id = :request AND status = 'PENDING')
                """).param("request", requestId).query(Boolean.class).single();
        if (pending) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette demande a déjà un paiement en cours.");
        }
    }

    private LockedRequest lockRequest(UUID id) {
        return jdbc.sql("""
                SELECT student_subject, student_name, transporter_id, status, from_city, to_city,
                       trip_date AS date, trip_time AS "time", volume_description, budget, notes, revision,
                       google_maps_url, furniture_photos_data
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

    private static String requireMoveText(String value) {
        String text = normalizeText(value);
        if (text == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Renseigne les villes et le volume du déménagement.");
        }
        return text;
    }

    private static String normalizeText(String value) {
        String text = value == null ? "" : TransportText.stripWhitespace(value);
        return text.isEmpty() ? null : text;
    }

    record Request(UUID id, String studentName, UUID transporterId, String transporterName, String fromCity,
                   String toCity, LocalDate date, @JsonFormat(pattern = TransportSchedule.TIME_FORMAT) LocalTime time,
                   String volumeDescription, BigDecimal budget, String notes, String googleMapsUrl,
                   @JsonIgnore String furniturePhotosData, String status, int revision, OffsetDateTime createdAt, boolean own) {
        @JsonProperty("furniturePhotos")
        List<String> furniturePhotos() {
            return TransportMoveAttachments.decodePhotos(furniturePhotosData);
        }
    }

    record Offer(UUID id, UUID requestId, UUID transporterId, String transporterName, BigDecimal price,
                 String notes, String status, OffsetDateTime createdAt) {}

    record Booking(UUID id, String studentName, UUID transporterId, String transporterName, UUID offerId,
                   String fromCity, String toCity, LocalDate date,
                   @JsonFormat(pattern = TransportSchedule.TIME_FORMAT) LocalTime time, String volumeDescription, String notes,
                   String googleMapsUrl, @JsonIgnore String furniturePhotosData, String status, OffsetDateTime createdAt,
                   boolean own, String paymentMethod, String paymentStatus, BigDecimal amount) {
        @JsonProperty("furniturePhotos")
        List<String> furniturePhotos() {
            return TransportMoveAttachments.decodePhotos(furniturePhotosData);
        }
    }

    record PreparedBooking(String customerName, UUID transporterId, UUID requestId, UUID offerId,
                           String fromCity, String toCity, LocalDate date, LocalTime time, String volume, String notes,
                           TransportMoveAttachments attachments, BigDecimal amount) {}

    private record CancelledBooking(String paymentMethod, UUID transporterId, UUID offerId, UUID requestId) {}

    private record LockedRequest(String studentSubject, String studentName, UUID transporterId, String status,
                                 String fromCity, String toCity, LocalDate date, LocalTime time, String volumeDescription,
                                 BigDecimal budget, String notes, int revision, String googleMapsUrl, String furniturePhotosData) {
        TransportMoveAttachments attachments() {
            return new TransportMoveAttachments(googleMapsUrl, furniturePhotosData);
        }
    }
}
