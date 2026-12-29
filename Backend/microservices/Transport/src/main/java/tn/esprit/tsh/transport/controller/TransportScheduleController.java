package tn.esprit.tsh.transport.controller;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transports")
class TransportScheduleController {

    private final TransportSchedule schedule;
    private final TransportOrders orders;

    TransportScheduleController(TransportSchedule schedule, TransportOrders orders) {
        this.schedule = schedule;
        this.orders = orders;
    }

    @GetMapping("/mon-planning")
    Planning own(@AuthenticationPrincipal Jwt jwt,
                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        var range = new TransportSchedule.DateRange(from, to);
        return new Planning(schedule.ownSlots(jwt.getSubject(), range), orders.scheduleBookings(jwt.getSubject(), range));
    }

    @PutMapping("/mon-planning/creneaux")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setSlot(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SlotInput input) {
        schedule.setSlot(jwt.getSubject(), input.date(), input.time(), input.available());
    }

    @GetMapping("/profils/{id}/creneaux")
    @SecurityRequirements
    List<TransportSchedule.Slot> available(@PathVariable UUID id,
                                          @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                          @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return schedule.publicSlots(id, new TransportSchedule.DateRange(from, to));
    }

    record Planning(List<TransportSchedule.Slot> slots, List<TransportOrders.Booking> reservations) {}

    record SlotInput(@NotNull LocalDate date,
                     @NotNull @JsonFormat(pattern = TransportSchedule.TIME_FORMAT, lenient = OptBoolean.FALSE) LocalTime time,
                     @NotNull Boolean available) {}
}
