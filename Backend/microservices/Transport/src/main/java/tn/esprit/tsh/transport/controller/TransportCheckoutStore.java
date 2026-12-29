package tn.esprit.tsh.transport.controller;

import java.math.BigDecimal;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

@Repository
class TransportCheckoutStore {
    private final JdbcClient jdbc;

    TransportCheckoutStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    boolean claim(Key key, String fingerprint, TransportPayments.Method method, OffsetDateTime expires) {
        return jdbc.sql("""
                INSERT INTO transport_checkouts (id, student_subject, input_fingerprint, method, expires_at)
                VALUES (:id, :subject, :fingerprint, :method, :expiresAt)
                ON CONFLICT DO NOTHING
                """).param("id", key.id()).param("subject", key.studentSubject())
                .param("fingerprint", fingerprint).param("method", method.name()).param("expiresAt", expires).update() == 1;
    }

    Checkout lock(Key key) {
        return jdbc.sql("""
                SELECT id, student_subject, input_fingerprint, method, status, customer_name, transporter_id, request_id,
                       offer_id, from_city, to_city, trip_date, trip_time, volume, notes, google_maps_url,
                       furniture_photos_data, amount, stripe_intent_id, stripe_amount_minor, expires_at
                FROM transport_checkouts WHERE id = :id AND student_subject = :subject FOR UPDATE
                """).param("id", key.id()).param("subject", key.studentSubject())
                .query(Checkout.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ce paiement est introuvable."));
    }

    void saveSelection(Key key, TransportOrders.PreparedBooking booking, String intentId, Long stripeAmount) {
        jdbc.sql("""
                UPDATE transport_checkouts
                SET customer_name = :name, transporter_id = :transporter, request_id = :request, offer_id = :offer,
                    from_city = :fromCity, to_city = :toCity, trip_date = :date, trip_time = :time, volume = :volume,
                    notes = :notes, google_maps_url = :maps, furniture_photos_data = :photos, amount = :amount,
                    stripe_intent_id = :intentId, stripe_amount_minor = :stripeAmount
                WHERE id = :id AND student_subject = :subject
                """)
                .param("id", key.id()).param("subject", key.studentSubject()).param("name", booking.customerName())
                .param("transporter", booking.transporterId()).param("request", booking.requestId())
                .param("offer", booking.offerId()).param("fromCity", booking.fromCity()).param("toCity", booking.toCity())
                .param("date", booking.date()).param("time", booking.time(), Types.TIME)
                .param("volume", booking.volume()).param("notes", booking.notes())
                .param("maps", booking.attachments().googleMapsUrl()).param("photos", booking.attachments().furniturePhotosData())
                .param("amount", booking.amount()).param("intentId", intentId).param("stripeAmount", stripeAmount, Types.BIGINT)
                .update();
    }

    void finish(Key key, TransportPayments.Status status) {
        jdbc.sql("""
                UPDATE transport_checkouts
                SET status = :status, customer_name = NULL, from_city = NULL, to_city = NULL,
                    volume = NULL, notes = NULL, google_maps_url = NULL, furniture_photos_data = NULL
                WHERE id = :id AND student_subject = :subject
                """).param("status", status.name()).param("id", key.id()).param("subject", key.studentSubject()).update();
    }

    List<Key> expired(OffsetDateTime now) {
        return jdbc.sql("""
                SELECT id, student_subject FROM transport_checkouts
                WHERE status = 'PENDING' AND expires_at <= :now ORDER BY expires_at LIMIT 20
                """).param("now", now).query(Key.class).list();
    }

    record Key(UUID id, String studentSubject) {}

    record Checkout(UUID id, String studentSubject, String inputFingerprint, TransportPayments.Method method,
                    TransportPayments.Status status, String customerName, UUID transporterId, UUID requestId,
                    UUID offerId, String fromCity, String toCity, LocalDate tripDate, LocalTime tripTime,
                    String volume, String notes, String googleMapsUrl, String furniturePhotosData, BigDecimal amount,
                    String stripeIntentId, Long stripeAmountMinor, OffsetDateTime expiresAt) {
        Key key() {
            return new Key(id, studentSubject);
        }

        TransportOrders.PreparedBooking selection() {
            return new TransportOrders.PreparedBooking(customerName, transporterId, requestId, offerId,
                    fromCity, toCity, tripDate, tripTime, volume, notes,
                    new TransportMoveAttachments(googleMapsUrl, furniturePhotosData), amount);
        }
    }
}
