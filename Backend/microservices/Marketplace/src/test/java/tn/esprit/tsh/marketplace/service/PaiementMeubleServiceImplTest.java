package tn.esprit.tsh.marketplace.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import tn.esprit.tsh.marketplace.client.UserClient;
import tn.esprit.tsh.marketplace.dto.PaiementRequest;
import tn.esprit.tsh.marketplace.dto.PaiementResponse;
import tn.esprit.tsh.marketplace.entity.*;
import tn.esprit.tsh.marketplace.repository.AnnonceMeubleRepository;
import tn.esprit.tsh.marketplace.repository.DemandeMeubleRepository;
import tn.esprit.tsh.marketplace.repository.PaiementMeubleRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaiementMeubleServiceImplTest {

    @Mock
    private PaiementMeubleRepository paiementRepository;
    @Mock
    private AnnonceMeubleRepository annonceRepository;
    @Mock
    private DemandeMeubleRepository demandeRepository;
    @Mock
    private UserClient userClient;
    @Mock
    private MarketplaceEventProducer eventProducer;

    @InjectMocks
    private PaiementMeubleServiceImpl service;

    @Test
    void cardPaymentStoresOnlyMaskedCardAndNeverLogsOrPublishesSensitiveData() {
        UUID annonceId = UUID.randomUUID();
        UUID vendeurId = UUID.randomUUID();
        UUID acheteurId = UUID.randomUUID();
        AnnonceMeuble annonce = AnnonceMeuble.builder()
                .id(annonceId)
                .vendeurId(vendeurId)
                .vendeurNom("Vendeur")
                .titre("Bureau")
                .typeOffre(TypeOffre.VENTE)
                .etat(EtatMeuble.BON_ETAT)
                .prix(new BigDecimal("180.00"))
                .ville("Tunis")
                .statut(StatutMeuble.ACTIVE)
                .datePublication(LocalDateTime.now())
                .build();

        when(annonceRepository.findById(annonceId)).thenReturn(Optional.of(annonce));
        when(demandeRepository.findByAnnonceIdAndStatutAndIdNot(eq(annonceId), eq(StatutDemande.EN_ATTENTE), any(UUID.class)))
                .thenReturn(List.of());
        when(paiementRepository.save(any(PaiementMeuble.class))).thenAnswer(inv -> {
            PaiementMeuble p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });

        Logger logger = (Logger) LoggerFactory.getLogger(PaiementMeubleServiceImpl.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            PaiementRequest req = new PaiementRequest(
                    MethodePaiement.CARTE_BANCAIRE,
                    "Etudiant TSH",
                    "4242 4242 4242 4242",
                    "12/28",
                    "123",
                    "Campus El Manar");

            PaiementResponse response = service.payer(annonceId, acheteurId, "Acheteur", req);

            assertEquals("**** **** **** 4242", response.carteMasquee());

            ArgumentCaptor<PaiementMeuble> paiementCaptor = ArgumentCaptor.forClass(PaiementMeuble.class);
            verify(paiementRepository).save(paiementCaptor.capture());
            PaiementMeuble saved = paiementCaptor.getValue();
            assertEquals("**** **** **** 4242", saved.getCarteMasquee());
            assertFalse(saved.toString().contains("4242 4242 4242 4242"));
            assertFalse(saved.toString().contains("123"));

            ArgumentCaptor<String> detailsCaptor = ArgumentCaptor.forClass(String.class);
            verify(eventProducer).publierEvenement(eq("PAIEMENT_EFFECTUE"), eq(String.valueOf(annonceId)), detailsCaptor.capture());
            String details = detailsCaptor.getValue();
            assertFalse(details.contains("4242 4242 4242 4242"));
            assertFalse(details.contains("4242424242424242"));
            assertFalse(details.contains("123"));

            String logs = appender.list.stream().map(ILoggingEvent::getFormattedMessage).reduce("", (a, b) -> a + "\n" + b);
            assertFalse(logs.contains("4242 4242 4242 4242"));
            assertFalse(logs.contains("4242424242424242"));
            assertFalse(logs.contains("123"));
        } finally {
            logger.detachAppender(appender);
        }
    }
}
