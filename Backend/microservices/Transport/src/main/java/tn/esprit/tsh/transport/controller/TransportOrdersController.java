package tn.esprit.tsh.transport.controller;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transports")
class TransportOrdersController {

    static final String STUDENT = "hasRole('USER') and !hasAnyRole('PROPRIETAIRE', 'TRANSPORTEUR', 'ADMIN')";
    private final TransportOrders orders;

    TransportOrdersController(TransportOrders orders) {
        this.orders = orders;
    }

    @GetMapping("/demandes")
    List<TransportOrders.Request> requests(@AuthenticationPrincipal Jwt jwt) {
        return orders.requests(jwt.getSubject());
    }

    @PostMapping("/demandes")
    @PreAuthorize(STUDENT)
    @ResponseStatus(HttpStatus.CREATED)
    TransportOrders.Request request(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody RequestInput input) {
        return orders.request(jwt.getSubject(), studentName(jwt), input);
    }

    @PutMapping("/demandes/{requestId}")
    @PreAuthorize(STUDENT)
    TransportOrders.Request updateRequest(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId,
                                          @Valid @RequestBody RequestInput input) {
        return orders.updateRequest(jwt.getSubject(), requestId, input);
    }

    @DeleteMapping("/demandes/{requestId}")
    @PreAuthorize(STUDENT)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteRequest(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId) {
        orders.deleteRequest(jwt.getSubject(), requestId);
    }

    @GetMapping("/offres")
    List<TransportOrders.Offer> offers(@AuthenticationPrincipal Jwt jwt) {
        return orders.offers(jwt.getSubject());
    }

    @PostMapping("/demandes/{requestId}/offres")
    @ResponseStatus(HttpStatus.CREATED)
    TransportOrders.Offer offer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId,
                                @Valid @RequestBody OfferInput input) {
        return orders.offer(jwt.getSubject(), requestId, input);
    }

    @GetMapping("/reservations")
    List<TransportOrders.Booking> bookings(@AuthenticationPrincipal Jwt jwt) {
        return orders.bookings(jwt.getSubject());
    }

    @PostMapping("/reservations")
    @PreAuthorize(STUDENT)
    @ResponseStatus(HttpStatus.CREATED)
    TransportOrders.Booking book(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody BookingInput input) {
        return orders.book(jwt.getSubject(), studentName(jwt), input);
    }

    @PatchMapping("/reservations/{id}/annulation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelBooking(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        orders.cancelBooking(jwt.getSubject(), id);
    }

    static String studentName(Jwt jwt) {
        String name = jwt.getClaimAsString("name");
        return name == null || name.isBlank() || name.length() > 255 ? "Étudiant" : name.strip();
    }

    record RequestInput(@NotBlank @Size(max = 100) String fromCity,
                        @NotBlank @Size(max = 100) String toCity,
                        @NotNull LocalDate date,
                        @JsonFormat(pattern = TransportSchedule.TIME_FORMAT, lenient = OptBoolean.FALSE) LocalTime time,
                        @NotBlank @Size(max = 400) String volumeDescription,
                        @DecimalMin("0") @Digits(integer = 9, fraction = 2) BigDecimal budget,
                        @Size(max = 1000) String notes,
                        UUID transporterId, @PositiveOrZero Integer requestRevision) {}

    record OfferInput(@NotNull @DecimalMin("0") @Digits(integer = 9, fraction = 2) BigDecimal price,
                      @Size(max = 1000) String notes, @PositiveOrZero Integer requestRevision) {}

    record BookingInput(UUID transporterId, @Size(max = 100) String fromCity,
                        @Size(max = 100) String toCity, LocalDate date,
                        @JsonFormat(pattern = TransportSchedule.TIME_FORMAT, lenient = OptBoolean.FALSE) LocalTime time,
                        @Size(max = 400) String volumeDescription, @Size(max = 1000) String notes,
                        UUID offerId) {}
}
