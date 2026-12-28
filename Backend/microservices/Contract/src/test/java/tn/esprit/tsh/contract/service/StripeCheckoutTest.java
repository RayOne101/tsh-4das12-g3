package tn.esprit.tsh.contract.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stripe.model.checkout.Session;
import com.stripe.service.checkout.SessionService;
import org.junit.jupiter.api.Test;
import tn.esprit.tsh.contract.entity.Paiement;
import tn.esprit.tsh.contract.entity.StatutPaiement;
import tn.esprit.tsh.contract.exception.ConflictException;
import tn.esprit.tsh.contract.exception.ForbiddenOperationException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StripeCheckoutTest {
    private static final String REFERENCE = "cs_test_demo";
    private final String secret = UUID.randomUUID().toString();
    private final SessionService sessions = mock(SessionService.class);
    private final StripeCheckout stripe = new StripeCheckout(sessions, "http://localhost", secret, new ObjectMapper());

    private String signer(String json, long date) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] signature = mac.doFinal((date + "." + json).getBytes(StandardCharsets.UTF_8));
        return "t=" + date + ",v1=" + HexFormat.of().formatHex(signature);
    }

    @Test
    void accepteSeulementLesEvenementsDeTestSignesEtRecents() throws Exception {
        var json = """
                {"livemode":false,"type":"checkout.session.completed","data":{"object":{"id":"cs_test_demo"}}}
                """;
        long date = Instant.now().getEpochSecond();
        var signature = signer(json, date);
        assertThat(stripe.referenceSignee(json, signature)).contains(REFERENCE);
        var expiration = json.replace("completed", "expired");
        assertThat(stripe.referenceSignee(expiration, signer(expiration, date))).contains(REFERENCE);
        assertThatThrownBy(() -> stripe.referenceSignee(expiration, signature))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> stripe.referenceSignee(json, signer(json, date - 600)))
                .isInstanceOf(ForbiddenOperationException.class);
        var live = json.replace("false", "true");
        assertThatThrownBy(() -> stripe.referenceSignee(live, signer(live, date)))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void relitLaSessionEtVerifieLeMontantDansLesDeuxDevises() throws Exception {
        var paiement = Paiement.builder().id(UUID.randomUUID()).referencePrestataire(REFERENCE)
                .montant(new BigDecimal("340.000")).montantStripeEur(new BigDecimal("100.00")).build();
        var session = new Session();
        session.setId(REFERENCE);
        session.setLivemode(false);
        session.setMode("payment");
        session.setClientReferenceId(paiement.getId().toString());
        session.setCurrency("eur");
        session.setAmountTotal(10000L);
        session.setMetadata(Map.of("tsh_millimes", "340000"));
        when(sessions.retrieve(REFERENCE)).thenReturn(session);
        session.setStatus("open");
        assertThat(stripe.verifier(paiement)).isEqualTo(StatutPaiement.EN_ATTENTE);
        session.setStatus("expired");
        assertThat(stripe.verifier(paiement)).isEqualTo(StatutPaiement.ECHOUE);
        session.setStatus("complete");
        session.setPaymentStatus("paid");
        assertThat(stripe.verifier(paiement)).isEqualTo(StatutPaiement.VALIDE);
        session.setAmountTotal(10001L);
        assertThatThrownBy(() -> stripe.verifier(paiement)).isInstanceOf(ConflictException.class);
        session.setAmountTotal(10000L);
        session.setMetadata(Map.of("tsh_millimes", "340001"));
        assertThatThrownBy(() -> stripe.verifier(paiement)).isInstanceOf(ConflictException.class);
    }
}
