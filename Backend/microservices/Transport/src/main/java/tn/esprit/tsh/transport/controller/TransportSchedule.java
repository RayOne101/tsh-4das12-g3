package tn.esprit.tsh.transport.controller;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class TransportSchedule {

    static final String TIME_FORMAT = "HH:mm";
    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");
    private static final String SLOTS = """
            SELECT s.slot_date AS date, s.slot_time AS "time"
            FROM transport_slots s
            WHERE s.transporter_id = :id AND s.slot_date BETWEEN :from AND :to
            """;
    private static final String SLOT_ORDER = "ORDER BY s.slot_date, s.slot_time";

    private final JdbcClient jdbc;
    private final TransporterProfiles profiles;

    TransportSchedule(JdbcClient jdbc, TransporterProfiles profiles) {
        this.jdbc = jdbc;
        this.profiles = profiles;
    }

    List<Slot> ownSlots(String subject, DateRange range) {
        UUID id = profiles.findByOwner(subject).orElseThrow(TransportSchedule::missingProfile).id();
        return slotQuery(SLOTS + SLOT_ORDER, id, range).query(Slot.class).list();
    }

    List<Slot> publicSlots(UUID id, DateRange range) {
        profiles.findActive(id).orElseThrow(TransportSchedule::missingProfile);
        LocalDateTime now = LocalDateTime.now(TUNIS);
        return slotQuery(SLOTS + """
                AND (s.slot_date > :today OR (s.slot_date = :today AND s.slot_time > :now))
                AND EXISTS (SELECT 1 FROM transporter_profiles p WHERE p.id = s.transporter_id AND p.active)
                AND NOT EXISTS (
                    SELECT 1 FROM transport_bookings b
                    WHERE b.transporter_id = s.transporter_id AND b.trip_date = s.slot_date AND b.status = 'BOOKED'
                      AND (b.trip_time IS NULL OR b.trip_time = s.slot_time)
                    UNION ALL
                    SELECT 1 FROM transport_checkouts c
                    WHERE c.transporter_id = s.transporter_id AND c.trip_date = s.slot_date
                      AND c.trip_time = s.slot_time AND c.status = 'PENDING'
                )
                """ + SLOT_ORDER, id, range)
                .param("today", now.toLocalDate()).param("now", now.toLocalTime())
                .query(Slot.class).list();
    }

    @Transactional
    void setSlot(String subject, LocalDate date, LocalTime time, boolean available) {
        requireUpcoming(date, time);
        UUID id = profiles.lockIdByOwner(subject).orElseThrow(TransportSchedule::missingProfile);
        if (booked(id, date, time)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce créneau est réservé.");
        }
        String sql = available ? """
                INSERT INTO transport_slots (transporter_id, slot_date, slot_time)
                VALUES (:id, :date, :time) ON CONFLICT DO NOTHING
                """ : """
                DELETE FROM transport_slots WHERE transporter_id = :id AND slot_date = :date AND slot_time = :time
                """;
        jdbc.sql(sql).param("id", id).param("date", date).param("time", time).update();
    }

    void requireAvailable(UUID id, LocalDate date, LocalTime time) {
        requireUpcoming(date, time);
        boolean published = jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM transport_slots
                    WHERE transporter_id = :id AND slot_date = :date AND slot_time = :time)
                """)
                .param("id", id).param("date", date).param("time", time).query(Boolean.class).single();
        if (!published || booked(id, date, time)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce créneau n’est plus disponible.");
        }
    }

    static LocalDate today() {
        return LocalDate.now(TUNIS);
    }

    private static void requireUpcoming(LocalDate date, LocalTime time) {
        if (time == null || time.getMinute() != 0 || time.getSecond() != 0 || time.getNano() != 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choisis un créneau à une heure entière.");
        }
        if (!date.atTime(time).isAfter(LocalDateTime.now(TUNIS))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce créneau est passé.");
        }
    }

    private boolean booked(UUID id, LocalDate date, LocalTime time) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM transport_bookings
                    WHERE transporter_id = :id AND trip_date = :date AND status = 'BOOKED'
                      AND (trip_time IS NULL OR trip_time = :time)
                    UNION ALL
                    SELECT 1 FROM transport_checkouts
                    WHERE transporter_id = :id AND trip_date = :date AND trip_time = :time AND status = 'PENDING')
                """)
                .param("id", id).param("date", date).param("time", time).query(Boolean.class).single();
    }

    private JdbcClient.StatementSpec slotQuery(String sql, UUID id, DateRange range) {
        return jdbc.sql(sql).param("id", id).param("from", range.from()).param("to", range.to());
    }

    private static ResponseStatusException missingProfile() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Ce profil transporteur est indisponible.");
    }

    record Slot(LocalDate date, @JsonFormat(pattern = TIME_FORMAT) LocalTime time) {}

    record DateRange(LocalDate from, LocalDate to) {
        DateRange {
            if (from.isAfter(to) || ChronoUnit.DAYS.between(from, to) > 30) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choisis une période de 31 jours maximum.");
            }
        }
    }
}
