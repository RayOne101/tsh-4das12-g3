package tn.esprit.tsh.transport.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.transport.payment.StripeTestPayments;
import tn.esprit.tsh.transport.payment.StripeTestPayments.PaymentIntent;

@Service
class TransportPayments {
    private static final Logger LOGGER = LoggerFactory.getLogger(TransportPayments.class);
    private static final String STRIPE_CURRENCY = "eur";
    private static final ZoneId TRIP_ZONE = ZoneId.of("Africa/Tunis");
    private static final long HOLD_MINUTES = 15;
    private static final long MIN_EUR_CENTS = 50;
    private static final long MAX_STRIPE_CENTS = 99_999_999;

    private final TransportOrders orders;
    private final TransportCheckoutStore checkouts;
    private final StripeTestPayments stripe;
    private final ObjectMapper json;
    private final TransactionTemplate transactions;
    private final BigDecimal eurPerDinar;

    TransportPayments(TransportOrders orders, TransportCheckoutStore checkouts, StripeTestPayments stripe,
                      ObjectMapper json, TransactionTemplate transactions,
                      @Value("${transport.stripe.eur-per-dinar:0.30}") BigDecimal eurPerDinar) {
        this.orders = orders;
        this.checkouts = checkouts;
        this.stripe = stripe;
        this.json = json;
        this.transactions = transactions;
        this.eurPerDinar = eurPerDinar;
    }

    @Transactional
    Result start(String subject, String name, TransportOrdersController.BookingInput input) {
        if (input.checkoutId() == null || input.method() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choisis un mode de paiement pour cette réservation.");
        }
        var key = new TransportCheckoutStore.Key(input.checkoutId(), subject);
        String fingerprint = fingerprint(input);
        OffsetDateTime expires = OffsetDateTime.now().plusMinutes(HOLD_MINUTES);
        if (!checkouts.claim(key, fingerprint, input.method(), expires)) {
            var checkout = checkouts.lock(key);
            if (!fingerprint.equals(checkout.inputFingerprint())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce paiement concerne une autre réservation.");
            }
            return status(checkout);
        }

        var selection = orders.prepareBooking(subject, name, input);
        if (input.expectedAmount() != null && selection.amount().compareTo(input.expectedAmount()) != 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Le tarif a changé. Ouvre à nouveau la réservation pour vérifier son prix.");
        }
        if (input.method() == Method.CASH) {
            orders.completeBooking(subject, selection, Method.CASH);
            checkouts.saveSelection(key, selection, null, null);
            checkouts.finish(key, Status.CASH_DUE);
            return result(checkouts.lock(key), Status.CASH_DUE, null);
        }

        OffsetDateTime departure = selection.date().atTime(selection.time()).atZone(TRIP_ZONE).toOffsetDateTime();
        if (departure.isBefore(expires)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Le départ est trop proche pour un paiement en ligne. Choisis les espèces ou un autre créneau.");
        }
        long cents = stripeCents(selection.amount());
        PaymentIntent intent = stripe.create(cents, STRIPE_CURRENCY, "transport-" + ownerFingerprint(subject) + "-" + key.id());
        verifyIntent(intent, intent.id(), cents);
        if (intent.clientSecret() == null || intent.clientSecret().isBlank()) {
            throw stripeMismatch();
        }
        checkouts.saveSelection(key, selection, intent.id(), cents);
        return result(checkouts.lock(key), Status.PENDING, intent.clientSecret());
    }

    PaymentConfig config() {
        return new PaymentConfig(stripe.mode().name());
    }

    @Transactional
    Result confirm(String subject, UUID id, String cardNumber) {
        var checkout = checkouts.lock(new TransportCheckoutStore.Key(id, subject));
        if (checkout.status() == Status.PENDING && checkout.method() == Method.STRIPE
                && cardNumber != null && !cardNumber.isBlank()) {
            stripe.confirmSandbox(checkout.stripeIntentId(), cardNumber);
        }
        return status(checkout);
    }

    @Transactional
    Result status(String subject, UUID id) {
        return status(checkouts.lock(new TransportCheckoutStore.Key(id, subject)));
    }

    private Result status(TransportCheckoutStore.Checkout checkout) {
        if (checkout.status() != Status.PENDING) {
            return result(checkout, checkout.status(), null);
        }
        PaymentIntent intent = retrieve(checkout);
        if (checkout.expiresAt().isBefore(OffsetDateTime.now())) {
            return cancelPending(checkout, intent);
        }
        return reconcile(checkout, intent);
    }

    @Transactional
    Result cancel(String subject, UUID id) {
        var checkout = checkouts.lock(new TransportCheckoutStore.Key(id, subject));
        return checkout.status() == Status.PENDING
                ? cancelPending(checkout, retrieve(checkout)) : result(checkout, checkout.status(), null);
    }

    @Scheduled(fixedDelayString = "${transport.stripe.reconciliation-delay-ms:60000}",
            initialDelayString = "${transport.stripe.reconciliation-delay-ms:60000}")
    void expirePending() {
        for (var key : checkouts.expired(OffsetDateTime.now())) {
            try {
                transactions.executeWithoutResult(transaction -> {
                    var checkout = checkouts.lock(key);
                    if (checkout.status() == Status.PENDING) {
                        cancelPending(checkout, retrieve(checkout));
                    }
                });
            } catch (RuntimeException error) {
                LOGGER.warn("Could not reconcile transport checkout {} ({})", key.id(), error.getClass().getSimpleName());
            }
        }
    }

    private Result cancelPending(TransportCheckoutStore.Checkout checkout, PaymentIntent intent) {
        if (!"succeeded".equals(intent.status()) && !"canceled".equals(intent.status())) {
            try {
                intent = stripe.cancel(intent.id());
                verifyIntent(intent, checkout.stripeIntentId(), checkout.stripeAmountMinor());
            } catch (ResponseStatusException error) {
                // A card may have been confirmed while cancellation was being sent.
                intent = retrieve(checkout);
                if (!"succeeded".equals(intent.status()) && !"canceled".equals(intent.status())) {
                    throw error;
                }
            }
        }
        return reconcile(checkout, intent);
    }

    private PaymentIntent retrieve(TransportCheckoutStore.Checkout checkout) {
        PaymentIntent intent = stripe.retrieve(checkout.stripeIntentId());
        verifyIntent(intent, checkout.stripeIntentId(), checkout.stripeAmountMinor());
        return intent;
    }

    private Result reconcile(TransportCheckoutStore.Checkout checkout, PaymentIntent intent) {
        if ("succeeded".equals(intent.status())) {
            orders.completeHeldBooking(checkout.studentSubject(), checkout.selection());
            checkouts.finish(checkout.key(), Status.PAID);
            return result(checkout, Status.PAID, null);
        }
        if ("canceled".equals(intent.status())) {
            checkouts.finish(checkout.key(), Status.CANCELLED);
            return result(checkout, Status.CANCELLED, null);
        }
        Status status = intent.failed() && "requires_payment_method".equals(intent.status()) ? Status.FAILED : Status.PENDING;
        return result(checkout, status, intent.clientSecret());
    }

    private void verifyIntent(PaymentIntent intent, String id, long amount) {
        if (id == null || !Objects.equals(id, intent.id()) || intent.livemode()
                || intent.amount() != amount || !STRIPE_CURRENCY.equals(intent.currency())
                || ("succeeded".equals(intent.status()) && intent.amountReceived() != amount)) {
            throw stripeMismatch();
        }
    }

    private long stripeCents(BigDecimal amount) {
        BigDecimal cents = amount.multiply(eurPerDinar).movePointRight(2).setScale(0, RoundingMode.HALF_UP);
        if (cents.compareTo(BigDecimal.valueOf(MIN_EUR_CENTS)) < 0
                || cents.compareTo(BigDecimal.valueOf(MAX_STRIPE_CENTS)) > 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Le montant est hors des limites du paiement en ligne de test. Choisis les espèces.");
        }
        return cents.longValueExact();
    }

    private Result result(TransportCheckoutStore.Checkout checkout, Status status, String clientSecret) {
        Long stripeAmount = checkout.stripeAmountMinor();
        return new Result(checkout.id(), status, clientSecret, checkout.amount(), "TND",
                stripeAmount == null ? null : BigDecimal.valueOf(stripeAmount, 2),
                stripeAmount == null ? null : "EUR", checkout.method(), stripe.isSandbox());
    }

    private static ResponseStatusException stripeMismatch() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Stripe a retourné un paiement différent de la réservation.");
    }

    private String fingerprint(TransportOrdersController.BookingInput input) {
        try {
            return sha256(json.writeValueAsBytes(input));
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("Unable to identify transport checkout input", error);
        }
    }

    private static String ownerFingerprint(String subject) {
        return sha256(subject.getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable", error);
        }
    }

    enum Method { CASH, STRIPE }

    enum Status { CASH_DUE, PENDING, PAID, FAILED, CANCELLED }

    record PaymentConfig(String mode) {}

    record Result(UUID id, Status status, String clientSecret, BigDecimal amount, String currency,
                  BigDecimal stripeAmount, String stripeCurrency, Method method, boolean sandbox) {}
}
