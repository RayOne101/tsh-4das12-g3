package tn.esprit.tsh.transport.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StripeTestPayments {

    private static final String PAYMENT_INTENTS_URL = "https://api.stripe.com/v1/payment_intents";
    private static final String API_VERSION = "2025-02-24.acacia";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(12);
    private static final Pattern TEST_KEY = Pattern.compile("(?:sk|rk)_test_[A-Za-z0-9_]+");
    private static final Pattern INTENT_ID = Pattern.compile("pi_[A-Za-z0-9]+");
    private static final Pattern CURRENCY_CODE = Pattern.compile("[a-z]{3}");
    private static final Pattern CARD_DIGITS = Pattern.compile("[0-9]{13,19}");
    private static final Set<String> DECLINED_CARDS = Set.of(
            "4000000000000002", "4000000000009995", "4000000000009987", "4000000000009979");

    private final HttpClient http;
    private final ObjectMapper json;
    private final String testKey;
    private final boolean sandboxAllowed;
    private final Map<String, PaymentIntent> sandboxIntents = new ConcurrentHashMap<>();
    private final Map<String, String> sandboxIdempotency = new ConcurrentHashMap<>();

    @Autowired
    public StripeTestPayments(ObjectMapper json,
                              @Value("${transport.stripe.secret-key:${STRIPE_SECRET_KEY:}}") String testKey,
                              @Value("${transport.stripe.sandbox.enabled:${TRANSPORT_STRIPE_SANDBOX:true}}") boolean sandboxAllowed) {
        this(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build(), json, testKey, sandboxAllowed);
    }

    StripeTestPayments(HttpClient http, ObjectMapper json, String testKey) {
        this(http, json, testKey, false);
    }

    StripeTestPayments(HttpClient http, ObjectMapper json, String testKey, boolean sandboxAllowed) {
        this.http = http;
        this.json = json;
        this.testKey = testKey.strip();
        this.sandboxAllowed = sandboxAllowed;
    }

    public enum Mode { STRIPE_TEST, SANDBOX, DISABLED }

    public Mode mode() {
        if (TEST_KEY.matcher(testKey).matches()) {
            return Mode.STRIPE_TEST;
        }
        if (sandboxAllowed && testKey.isEmpty()) {
            return Mode.SANDBOX;
        }
        return Mode.DISABLED;
    }

    public boolean isSandbox() {
        return mode() == Mode.SANDBOX;
    }

    public PaymentIntent create(long amount, String currency, String idempotencyKey) {
        String currencyCode = currency.toLowerCase(Locale.ROOT);
        if (amount <= 0 || !CURRENCY_CODE.matcher(currencyCode).matches()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Le montant à payer est invalide.");
        }
        if (isSandbox()) {
            return sandboxCreate(amount, currencyCode, idempotencyKey);
        }

        String form = "amount=" + amount + "&currency=" + currencyCode
                + "&payment_method_types%5B%5D=card&capture_method=automatic&description="
                + URLEncoder.encode("Réservation de transport TSH", StandardCharsets.UTF_8);
        HttpRequest request = request(PAYMENT_INTENTS_URL)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Idempotency-Key", idempotencyKey)
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        PaymentIntent intent = send(request);
        if (intent.amount() != amount || !intent.currency().equals(currencyCode) || intent.clientSecret() == null) {
            throw stripeUnavailable();
        }
        return intent;
    }

    public PaymentIntent retrieve(String id) {
        if (isSandbox()) {
            return sandboxRetrieve(id);
        }
        PaymentIntent intent = send(request(intentUrl(id)).GET().build());
        return requireIdentity(id, intent);
    }

    public PaymentIntent cancel(String id) {
        if (isSandbox()) {
            PaymentIntent current = sandboxRetrieve(id);
            if ("succeeded".equals(current.status()) || "canceled".equals(current.status())) {
                return current;
            }
            PaymentIntent canceled = new PaymentIntent(current.id(), current.clientSecret(), "canceled",
                    current.amount(), current.currency(), false, 0, false);
            sandboxIntents.put(current.id(), canceled);
            return canceled;
        }
        HttpRequest request = request(intentUrl(id) + "/cancel")
                .header("Idempotency-Key", "tsh-transport-cancel-" + id)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        PaymentIntent intent;
        try {
            intent = requireIdentity(id, send(request));
        } catch (ResponseStatusException exception) {
            intent = retrieve(id);
        }
        return switch (intent.status()) {
            case "canceled", "succeeded", "processing" -> intent;
            default -> throw stripeUnavailable();
        };
    }

    /** Confirme une carte de test en mode bac à sable local, sans appeler Stripe. */
    public PaymentIntent confirmSandbox(String id, String cardNumber) {
        if (!isSandbox()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La confirmation simulée est uniquement disponible en mode bac à sable.");
        }
        String digits = cardNumber == null ? "" : cardNumber.replaceAll("[\\s-]", "");
        if (!CARD_DIGITS.matcher(digits).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Numéro de carte de test invalide.");
        }
        PaymentIntent current = sandboxRetrieve(id);
        boolean declined = DECLINED_CARDS.contains(digits) || digits.startsWith("4000");
        PaymentIntent confirmed = new PaymentIntent(current.id(), current.clientSecret(),
                declined ? "requires_payment_method" : "succeeded", current.amount(), current.currency(),
                false, declined ? 0 : current.amount(), declined);
        sandboxIntents.put(current.id(), confirmed);
        return confirmed;
    }

    private PaymentIntent sandboxCreate(long amount, String currencyCode, String idempotencyKey) {
        if (idempotencyKey != null) {
            String existing = sandboxIdempotency.get(idempotencyKey);
            if (existing != null) {
                PaymentIntent intent = sandboxIntents.get(existing);
                if (intent != null && intent.amount() == amount && intent.currency().equals(currencyCode)) {
                    return intent;
                }
                throw stripeUnavailable();
            }
        }
        String id = "pi_" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);
        PaymentIntent intent = new PaymentIntent(id, id + "_secret_sandbox", "requires_payment_method",
                amount, currencyCode, false, 0, false);
        sandboxIntents.put(id, intent);
        if (idempotencyKey != null) {
            sandboxIdempotency.put(idempotencyKey, id);
        }
        return intent;
    }

    private PaymentIntent sandboxRetrieve(String id) {
        if (id == null || !INTENT_ID.matcher(id).matches()) {
            throw stripeUnavailable();
        }
        PaymentIntent intent = sandboxIntents.get(id);
        if (intent == null) {
            throw stripeUnavailable();
        }
        return requireIdentity(id, intent);
    }

    private static String intentUrl(String id) {
        if (id == null || !INTENT_ID.matcher(id).matches()) {
            throw stripeUnavailable();
        }
        return PAYMENT_INTENTS_URL + "/" + id;
    }

    private static PaymentIntent requireIdentity(String id, PaymentIntent intent) {
        if (!intent.id().equals(id)) {
            throw stripeUnavailable();
        }
        return intent;
    }

    private HttpRequest.Builder request(String url) {
        if (!TEST_KEY.matcher(testKey).matches()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Le paiement en ligne nécessite une clé Stripe de test côté serveur.");
        }
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json")
                .header("Stripe-Version", API_VERSION)
                .header("Authorization", "Bearer " + testKey);
    }

    private PaymentIntent send(HttpRequest request) {
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw stripeUnavailable();
            }
            return parse(response.body());
        } catch (IOException exception) {
            throw stripeUnavailable();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw stripeUnavailable();
        }
    }

    private PaymentIntent parse(String responseBody) throws IOException {
        JsonNode data = json.readTree(responseBody);
        if (data == null) {
            throw stripeUnavailable();
        }
        String id = data.path("id").asText();
        String status = data.path("status").asText();
        String currency = data.path("currency").asText();
        JsonNode amount = data.path("amount");
        JsonNode amountReceived = data.path("amount_received");
        JsonNode live = data.path("livemode");
        if (!"payment_intent".equals(data.path("object").asText()) || !INTENT_ID.matcher(id).matches()
                || status.isBlank() || !CURRENCY_CODE.matcher(currency).matches()
                || !amount.isIntegralNumber() || !amount.canConvertToLong() || amount.longValue() <= 0
                || !amountReceived.isIntegralNumber() || !amountReceived.canConvertToLong()
                || amountReceived.longValue() < 0 || amountReceived.longValue() > amount.longValue()
                || !live.isBoolean() || live.booleanValue()) {
            throw stripeUnavailable();
        }
        if ("succeeded".equals(status) && amountReceived.longValue() != amount.longValue()) {
            throw stripeUnavailable();
        }
        boolean failed = data.path("last_payment_error").isObject();
        return new PaymentIntent(id, data.path("client_secret").asText(null), status, amount.longValue(), currency,
                false, amountReceived.longValue(), failed);
    }

    private static ResponseStatusException stripeUnavailable() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Impossible de vérifier le paiement auprès de Stripe.");
    }

    public record PaymentIntent(String id, String clientSecret, String status, long amount, String currency,
                                boolean livemode, long amountReceived, boolean failed) {
        @Override
        public String toString() {
            return "PaymentIntent[id=%s, status=%s, amount=%d, currency=%s, livemode=%s]"
                    .formatted(id, status, amount, currency, livemode);
        }
    }
}
