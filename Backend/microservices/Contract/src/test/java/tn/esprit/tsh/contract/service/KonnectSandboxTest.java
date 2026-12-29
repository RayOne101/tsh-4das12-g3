package tn.esprit.tsh.contract.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.contract.entity.Paiement;
import tn.esprit.tsh.contract.entity.StatutPaiement;
import tn.esprit.tsh.contract.exception.ConflictException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KonnectSandboxTest {
    private final Paiement paiement = Paiement.builder().id(UUID.randomUUID())
            .montant(new BigDecimal("620.125")).referencePrestataire("ref-test").build();

    private KonnectSandbox serveur(String json) {
        var builder = RestClient.builder().requestInterceptor((request, body, execution) -> {
            assertThat(request.getURI().getHost()).isEqualTo("api.sandbox.konnect.network");
            assertThat(request.getHeaders().getFirst("x-api-key")).isEqualTo("cle-test");
            if (body.length > 0) {
                assertThat(request.getURI().getPath()).isEqualTo("/api/v2/payments/init-payment");
                var data = new ObjectMapper().readTree(body);
                assertThat(data.path("amount").longValue()).isEqualTo(620125);
                assertThat(data.path("token").asText()).isEqualTo("TND");
                assertThat(data.path("acceptedPaymentMethods").size()).isOne();
                assertThat(data.path("acceptedPaymentMethods").get(0).asText()).isEqualTo("bank_card");
                assertThat(data.path("addPaymentFeesToAmount").asBoolean(true)).isFalse();
                assertThat(data.path("checkoutForm").asBoolean(true)).isFalse();
                assertThat(data.path("orderId").asText()).isEqualTo(paiement.getId().toString());
                assertThat(data.path("receiverWalletId").asText()).isEqualTo("wallet-test");
            } else {
                assertThat(request.getURI().getPath()).isEqualTo("/api/v2/payments/ref-test");
            }
            var response = new MockClientHttpResponse(json.getBytes(StandardCharsets.UTF_8), HttpStatus.OK);
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            return response;
        });
        return new KonnectSandbox(builder, "cle-test", "wallet-test", "");
    }

    @Test
    void configurationIncompleteNeContactePasKonnect() {
        var builder = RestClient.builder().requestInterceptor((request, body, execution) -> {
            throw new AssertionError("Aucun appel externe attendu");
        });
        var client = new KonnectSandbox(builder, "", "wallet-test", "");
        assertThatThrownBy(() -> client.initialiser(paiement))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void initialiserEnMillimesEtEnregistrerLaReference() {
        var client = serveur("""
                {"paymentRef":"nouvelle-ref","payUrl":"https://dev.konnect.network/test"}
                """);
        client.initialiser(paiement);
        assertThat(paiement.getReferencePrestataire()).isEqualTo("nouvelle-ref");
        assertThat(paiement.getUrlPaiement()).isEqualTo("https://dev.konnect.network/test");
    }

    @Test
    void refuserUnLienExterne() {
        var client = serveur("""
                {"paymentRef":"nouvelle-ref","payUrl":"https://konnect.network.example.org/test"}
                """);
        assertThatThrownBy(() -> client.initialiser(paiement)).isInstanceOf(ResponseStatusException.class);
        assertThat(paiement.getUrlPaiement()).isNull();
    }

    private String confirmation() {
        return """
                {"payment":{"id":"ref-test","orderId":"%s","token":"TND","amountDue":620125,
                            "reachedAmount":620125,"status":"completed"}}
                """.formatted(paiement.getId());
    }

    @Test
    void distinguerPaiementTermineEtEnAttente() {
        assertThat(serveur(confirmation()).verifier(paiement)).isEqualTo(StatutPaiement.VALIDE);
        assertThat(serveur(confirmation().replace("completed", "pending")).verifier(paiement))
                .isEqualTo(StatutPaiement.EN_ATTENTE);
    }

    @Test
    void refuserUneConfirmationIncoherente() {
        String valide = confirmation();
        for (String invalide : new String[]{
                valide.replace("ref-test", "autre"),
                valide.replace(paiement.getId().toString(), "autre"),
                valide.replace("TND", "EUR"),
                valide.replaceFirst("620125", "620124"),
                valide.replace("620125,", "620125.5,"),
                valide.replace("reachedAmount", "inconnu")
        }) {
            assertThatThrownBy(() -> serveur(invalide).verifier(paiement)).isInstanceOf(ConflictException.class);
        }
    }
}
