package tn.esprit.tsh.transport.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class StripeTestPaymentsTest {

    @Mock
    private HttpClient http;
    @Mock
    private HttpResponse<String> response;
    @Mock
    private HttpResponse<String> failedResponse;

    @Test
    void createsAnIntentWithAStableIdempotencyKey() throws Exception {
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(intent("requires_payment_method", 0, false, "null"));
        when(http.<String>send(any(HttpRequest.class), any())).thenReturn(response);

        StripeTestPayments.PaymentIntent payment = adapter().create(2500, "EUR", "transport-test-reservation");

        ArgumentCaptor<HttpRequest> request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(request.capture(), any());
        assertThat(request.getValue().uri().toString()).isEqualTo("https://api.stripe.com/v1/payment_intents");
        assertThat(request.getValue().method()).isEqualTo("POST");
        assertThat(request.getValue().headers().firstValue("Idempotency-Key")).contains("transport-test-reservation");
        assertThat(payment.clientSecret()).isEqualTo("pi_example_secret_fixture");
        assertThat(payment.toString()).doesNotContain(payment.clientSecret());
    }

    @Test
    void declinesLiveCredentialWithoutCallingStripe() {
        StripeTestPayments stripe = new StripeTestPayments(http, new ObjectMapper(), "sk_live_fixture");

        assertThatThrownBy(() -> stripe.create(2500, "eur", "transport-test-reservation"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        verifyNoInteractions(http);
    }

    @Test
    void declinesAnUnverifiedChargeEvenIfStripeReportsSucceeded() throws Exception {
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(intent("succeeded", 2000, false, "null"));
        when(http.<String>send(any(HttpRequest.class), any())).thenReturn(response);

        assertThatThrownBy(() -> adapter().retrieve("pi_example"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void declinesAnUnexpectedLiveIntent() throws Exception {
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(intent("succeeded", 2500, true, "null"));
        when(http.<String>send(any(HttpRequest.class), any())).thenReturn(response);

        assertThatThrownBy(() -> adapter().retrieve("pi_example"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void tellsAnUnconfirmedIntentApartFromARefusedCard() throws Exception {
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(intent("requires_payment_method", 0, false, "{\"code\":\"card_declined\"}"));
        when(http.<String>send(any(HttpRequest.class), any())).thenReturn(response);

        assertThat(adapter().retrieve("pi_example").failed()).isTrue();
    }

    @Test
    void checksThePaymentWhenItFinishesDuringCancellation() throws Exception {
        when(failedResponse.statusCode()).thenReturn(400);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(intent("succeeded", 2500, false, "null"));
        when(http.<String>send(any(HttpRequest.class), any())).thenReturn(failedResponse).thenReturn(response);

        StripeTestPayments.PaymentIntent payment = adapter().cancel("pi_example");

        assertThat(payment.status()).isEqualTo("succeeded");
        assertThat(payment.amountReceived()).isEqualTo(2500);
        ArgumentCaptor<HttpRequest> request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(2)).send(request.capture(), any());
        assertThat(request.getAllValues()).extracting(HttpRequest::method).containsExactly("POST", "GET");
        assertThat(request.getAllValues()).extracting(value -> value.uri().getPath())
                .containsExactly("/v1/payment_intents/pi_example/cancel", "/v1/payment_intents/pi_example");
    }

    @Test
    void usesLocalSandboxWhenNoKeyIsConfigured() {
        StripeTestPayments sandbox = sandbox();

        assertThat(sandbox.mode()).isEqualTo(StripeTestPayments.Mode.SANDBOX);
        assertThat(sandbox.isSandbox()).isTrue();

        StripeTestPayments.PaymentIntent created = sandbox.create(2500, "EUR", "transport-sandbox-1");
        assertThat(created.status()).isEqualTo("requires_payment_method");
        assertThat(created.amount()).isEqualTo(2500);
        assertThat(created.currency()).isEqualTo("eur");
        assertThat(created.clientSecret()).isNotBlank();
        assertThat(sandbox.create(2500, "EUR", "transport-sandbox-1")).isEqualTo(created);
        assertThat(sandbox.retrieve(created.id())).isEqualTo(created);
        verifyNoInteractions(http);

        StripeTestPayments.PaymentIntent declined = sandbox.confirmSandbox(created.id(), "4000 0000 0000 0002");
        assertThat(declined.status()).isEqualTo("requires_payment_method");
        assertThat(declined.failed()).isTrue();
        assertThat(sandbox.retrieve(created.id()).failed()).isTrue();

        StripeTestPayments.PaymentIntent paid = sandbox.confirmSandbox(created.id(), "4242 4242 4242 4242");
        assertThat(paid.status()).isEqualTo("succeeded");
        assertThat(paid.amountReceived()).isEqualTo(2500);
        assertThat(paid.failed()).isFalse();
        assertThat(sandbox.cancel(created.id())).isEqualTo(paid);
    }

    @Test
    void cancelsAnUnpaidSandboxIntent() {
        StripeTestPayments sandbox = sandbox();
        String id = sandbox.create(1500, "eur", "transport-sandbox-2").id();

        assertThat(sandbox.cancel(id).status()).isEqualTo("canceled");
        assertThat(sandbox.retrieve(id).status()).isEqualTo("canceled");
    }

    @Test
    void disablesSandboxForALiveOrInvalidKey() {
        assertThat(new StripeTestPayments(http, new ObjectMapper(), "sk_live_fixture", true).mode())
                .isEqualTo(StripeTestPayments.Mode.DISABLED);
        assertThat(new StripeTestPayments(http, new ObjectMapper(), "", false).mode())
                .isEqualTo(StripeTestPayments.Mode.DISABLED);
    }

    @Test
    void refusesSandboxConfirmationAgainstRealStripe() {
        StripeTestPayments stripe = adapter();

        assertThatThrownBy(() -> stripe.confirmSandbox("pi_example", "4242424242424242"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(http);
    }

    private StripeTestPayments adapter() {
        return new StripeTestPayments(http, new ObjectMapper(), "sk_test_fixture");
    }

    private StripeTestPayments sandbox() {
        return new StripeTestPayments(http, new ObjectMapper(), "", true);
    }

    private static String intent(String status, long received, boolean live, String lastError) {
        return """
                {"id":"pi_example","object":"payment_intent","status":"%s","currency":"eur","amount":2500,
                 "amount_received":%d,"livemode":%b,"last_payment_error":%s,"client_secret":"pi_example_secret_fixture"}
                """.formatted(status, received, live, lastError);
    }
}
