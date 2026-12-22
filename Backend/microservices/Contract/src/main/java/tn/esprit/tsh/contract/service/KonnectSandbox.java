package tn.esprit.tsh.contract.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.contract.entity.Paiement;
import tn.esprit.tsh.contract.entity.StatutPaiement;
import tn.esprit.tsh.contract.exception.ConflictException;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class KonnectSandbox {
    private final RestClient client;
    private final boolean configured;
    private final String wallet;
    private final String webhook;

    public KonnectSandbox(RestClient.Builder builder,
                          @Value("${konnect.api-key:}") String apiKey,
                          @Value("${konnect.wallet-id:}") String wallet,
                          @Value("${konnect.webhook-url:}") String webhook) {
        this.wallet = wallet;
        this.configured = !wallet.isBlank() && !apiKey.isBlank();
        this.webhook = webhook;
        var http = new SimpleClientHttpRequestFactory();
        http.setConnectTimeout(4000);
        http.setReadTimeout(8000);
        client = builder.baseUrl("https://api.sandbox.konnect.network/api/v2")
                .requestFactory(http)
                .defaultHeader("x-api-key", apiKey)
                .build();
    }

    public void initialiser(Paiement paiement) {
        verifierConfiguration();
        Map<String, Object> body = new HashMap<>();
        body.put("receiverWalletId", wallet);
        body.put("token", "TND");
        body.put("amount", millimes(paiement));
        body.put("type", "immediate");
        body.put("acceptedPaymentMethods", List.of("bank_card"));
        body.put("addPaymentFeesToAmount", false);
        body.put("checkoutForm", false);
        body.put("description", "TSH - Paiement de test par carte");
        body.put("orderId", paiement.getId().toString());
        if (!webhook.isBlank()) {
            body.put("webhook", webhook);
        }
        try {
            JsonNode result = client.post().uri("/payments/init-payment")
                    .body(body).retrieve().body(JsonNode.class);
            if (result == null || result.path("paymentRef").asText("").isBlank()) {
                throw indisponible();
            }
            URI url = URI.create(result.path("payUrl").asText(""));
            if (!"https".equals(url.getScheme()) || url.getHost() == null
                    || !url.getHost().endsWith(".konnect.network")) {
                throw indisponible();
            }
            paiement.setReferencePrestataire(result.get("paymentRef").asText());
            paiement.setUrlPaiement(url.toString());
        } catch (RestClientException | IllegalArgumentException ex) {
            throw indisponible();
        }
    }

    public StatutPaiement verifier(Paiement paiement) {
        verifierConfiguration();
        JsonNode result;
        try {
            result = client.get().uri("/payments/{id}", paiement.getReferencePrestataire())
                    .retrieve().body(JsonNode.class);
        } catch (RestClientException ex) {
            throw indisponible();
        }
        if (result == null) {
            throw indisponible();
        }
        JsonNode details = result.path("payment");
        String id = details.path("id").asText(details.path("_id").asText());
        long attendu = millimes(paiement);
        if (!paiement.getReferencePrestataire().equals(id)
                || !paiement.getId().toString().equals(details.path("orderId").asText())
                || !"TND".equals(details.path("token").asText())
                || !montantExact(details.path("amountDue"), attendu)) {
            throw new ConflictException("Les informations Konnect ne correspondent pas au paiement");
        }
        return switch (details.path("status").asText()) {
            case "completed" -> {
                if (!montantExact(details.path("reachedAmount"), attendu)) {
                    throw new ConflictException("Montant Konnect incorrect");
                }
                yield StatutPaiement.VALIDE;
            }
            case "pending" -> StatutPaiement.EN_ATTENTE;
            case "expired", "failed", "canceled" -> StatutPaiement.ECHOUE;
            default -> throw indisponible();
        };
    }

    private void verifierConfiguration() {
        if (!configured) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Konnect Sandbox n’est pas configuré. Vérifie la clé de test et le portefeuille sur le serveur.");
        }
    }

    private boolean montantExact(JsonNode valeur, long attendu) {
        return valeur.isIntegralNumber() && valeur.canConvertToLong() && valeur.longValue() == attendu;
    }

    private long millimes(Paiement paiement) {
        return paiement.getMontant().movePointRight(3).longValueExact();
    }

    private ResponseStatusException indisponible() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Konnect Sandbox indisponible");
    }
}
