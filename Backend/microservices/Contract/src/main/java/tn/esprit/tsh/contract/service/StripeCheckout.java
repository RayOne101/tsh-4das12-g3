package tn.esprit.tsh.contract.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stripe.StripeClient;
import com.stripe.exception.AuthenticationException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.net.Webhook;
import com.stripe.param.checkout.SessionCreateParams;
import com.stripe.param.checkout.SessionCreateParams.LineItem;
import com.stripe.service.checkout.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.contract.entity.Paiement;
import tn.esprit.tsh.contract.entity.StatutPaiement;
import tn.esprit.tsh.contract.exception.ConflictException;
import tn.esprit.tsh.contract.exception.ForbiddenOperationException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.Optional;

@Component
public class StripeCheckout {
    // Coefficient de démonstration uniquement. Le bail reste en dinars.
    private static final BigDecimal TND_PAR_EURO_TEST = new BigDecimal("3.400");
    private final SessionService sessions;
    private final String retour;
    private final String secretWebhook;
    private final ObjectMapper mapper;

    @Autowired
    public StripeCheckout(@Value("${stripe.secret-key:}") String cle,
                          @Value("${stripe.return-url}") String retour,
                          @Value("${stripe.webhook-secret:}") String secretWebhook,
                          ObjectMapper mapper) {
        this(cle.startsWith("sk_test_") ? StripeClient.builder().setApiKey(cle)
                .setConnectTimeout(4000).setReadTimeout(8000).setMaxNetworkRetries(1)
                .build().v1().checkout().sessions() : null, retour, secretWebhook, mapper);
    }

    StripeCheckout(SessionService sessions, String retour, String secretWebhook, ObjectMapper mapper) {
        this.sessions = sessions;
        this.retour = retour;
        this.secretWebhook = secretWebhook;
        this.mapper = mapper;
    }

    public void initialiser(Paiement paiement) {
        verifierConfiguration();
        String id = paiement.getId().toString();
        BigDecimal euros = paiement.getMontant().divide(TND_PAR_EURO_TEST, 2, RoundingMode.HALF_UP);
        if (euros.compareTo(new BigDecimal("0.50")) < 0 || euros.compareTo(new BigDecimal("999999.99")) > 0) {
            throw new IllegalArgumentException("Le montant de test doit être compris entre 0,50 et 999 999,99 EUR");
        }
        paiement.setMontantStripeEur(euros);
        String libelle = switch (paiement.getTypePaiement()) {
            case LOYER -> "Loyer";
            case DEPOT_GARANTIE -> "Dépôt de garantie";
            case CHARGES -> "Charges";
        };
        var produit = LineItem.PriceData.ProductData.builder()
                .setName("TSH · " + libelle + " (test)")
                .setDescription(paiement.getMontant().toPlainString() + " DT · Taux fictif de 3,400 DT par euro · Aucun débit réel")
                .build();
        var prix = LineItem.PriceData.builder().setCurrency("eur")
                .setUnitAmount(centimes(paiement)).setProductData(produit).build();
        var params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setLocale(SessionCreateParams.Locale.FR)
                .setAdaptivePricing(SessionCreateParams.AdaptivePricing.builder().setEnabled(false).build())
                .addAllowedPaymentMethodType(SessionCreateParams.AllowedPaymentMethodType.CARD)
                .addLineItem(LineItem.builder().setQuantity(1L).setPriceData(prix).build())
                .setClientReferenceId(id)
                .putMetadata("tsh_millimes", millimes(paiement))
                .setSuccessUrl(retour + "?stripe=" + id)
                .setCancelUrl(retour + "?stripe=" + id)
                .build();
        try {
            Session session = sessions.create(params, RequestOptions.builder().setIdempotencyKey(id).build());
            if (session.getId() == null || !session.getId().startsWith("cs_test_")
                    || !Boolean.FALSE.equals(session.getLivemode()) || session.getUrl() == null) {
                throw new ConflictException("Session de test Stripe invalide");
            }
            URI url = URI.create(session.getUrl());
            if (!"https".equals(url.getScheme()) || !"checkout.stripe.com".equals(url.getHost())
                    || url.getUserInfo() != null || url.getPort() != -1) {
                throw new ConflictException("Lien de paiement Stripe invalide");
            }
            paiement.setReferencePrestataire(session.getId());
            paiement.setUrlPaiement(session.getUrl());
        } catch (StripeException ex) {
            throw indisponible(ex);
        }
    }

    public StatutPaiement verifier(Paiement paiement) {
        verifierConfiguration();
        Session session;
        try {
            session = sessions.retrieve(paiement.getReferencePrestataire());
        } catch (StripeException ex) {
            throw indisponible(ex);
        }
        if (!Boolean.FALSE.equals(session.getLivemode()) || !"payment".equals(session.getMode())
                || !paiement.getReferencePrestataire().equals(session.getId())
                || !paiement.getId().toString().equals(session.getClientReferenceId())
                || !"eur".equals(session.getCurrency()) || session.getAmountTotal() == null
                || session.getAmountTotal() != centimes(paiement)
                || session.getMetadata() == null || !millimes(paiement).equals(session.getMetadata().get("tsh_millimes"))) {
            throw new ConflictException("La session Stripe ne correspond pas à ce paiement");
        }
        if ("complete".equals(session.getStatus()) && "paid".equals(session.getPaymentStatus())) {
            return StatutPaiement.VALIDE;
        }
        if ("expired".equals(session.getStatus())) return StatutPaiement.ECHOUE;
        return StatutPaiement.EN_ATTENTE;
    }

    public Optional<String> referenceSignee(String payload, String signature) {
        if (secretWebhook.isBlank()) throw new ForbiddenOperationException("Webhook Stripe désactivé");
        try {
            Webhook.Signature.verifyHeader(payload, signature, secretWebhook, 300);
            var event = mapper.readTree(payload);
            if (!event.path("livemode").isBoolean() || event.path("livemode").asBoolean()) {
                throw new ForbiddenOperationException("Seuls les événements Stripe de test sont autorisés");
            }
            return switch (event.path("type").asText()) {
                case "checkout.session.completed", "checkout.session.expired" ->
                        Optional.of(event.path("data").path("object").path("id").asText())
                                .filter(id -> id.startsWith("cs_test_"));
                default -> Optional.empty();
            };
        } catch (SignatureVerificationException | JsonProcessingException | IllegalArgumentException ex) {
            throw new ForbiddenOperationException("Notification Stripe invalide");
        }
    }

    private long centimes(Paiement paiement) {
        return paiement.getMontantStripeEur().movePointRight(2).longValueExact();
    }

    private String millimes(Paiement paiement) {
        return paiement.getMontant().movePointRight(3).toBigIntegerExact().toString();
    }

    private void verifierConfiguration() {
        if (sessions == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Stripe Checkout nécessite une clé de test sk_test_ sur le serveur.");
        }
    }

    private ResponseStatusException indisponible(StripeException ex) {
        String detail = ex instanceof AuthenticationException
                ? "Stripe a refusé la clé de test. Vérifie la configuration du serveur."
                : "Stripe Checkout est indisponible. Réessaie dans un instant.";
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, detail);
    }
}
