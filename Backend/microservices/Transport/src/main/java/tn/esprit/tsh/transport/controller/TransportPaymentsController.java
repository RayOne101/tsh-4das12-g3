package tn.esprit.tsh.transport.controller;

import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transports/paiements")
class TransportPaymentsController {
    private final TransportPayments payments;
    private final TransportAccountNames accountNames;

    TransportPaymentsController(TransportPayments payments, TransportAccountNames accountNames) {
        this.payments = payments;
        this.accountNames = accountNames;
    }

    @GetMapping("/config")
    ResponseEntity<TransportPayments.PaymentConfig> config() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(payments.config());
    }

    @PostMapping
    ResponseEntity<TransportPayments.Result> start(@AuthenticationPrincipal Jwt jwt,
                                                    @Valid @RequestBody TransportOrdersController.BookingInput input) {
        String customerName = input.offerId() == null ? accountNames.resolve(jwt, "Client") : null;
        var result = payments.start(jwt.getSubject(), customerName, input);
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(result);
    }

    @GetMapping("/{id}")
    ResponseEntity<TransportPayments.Result> get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(payments.status(jwt.getSubject(), id));
    }

    @PostMapping("/{id}/confirmation")
    ResponseEntity<TransportPayments.Result> confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                                      @RequestBody(required = false) Map<String, String> body) {
        String card = body == null ? null : body.get("cardNumber");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(payments.confirm(jwt.getSubject(), id, card));
    }

    @DeleteMapping("/{id}")
    ResponseEntity<TransportPayments.Result> cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(payments.cancel(jwt.getSubject(), id));
    }
}
