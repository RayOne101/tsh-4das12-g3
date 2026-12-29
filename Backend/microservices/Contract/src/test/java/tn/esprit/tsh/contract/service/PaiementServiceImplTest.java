package tn.esprit.tsh.contract.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.tsh.contract.dto.PaiementInitRequest;
import tn.esprit.tsh.contract.dto.PaiementResponse;
import tn.esprit.tsh.contract.dto.PaiementWebhookRequest;
import tn.esprit.tsh.contract.entity.*;
import tn.esprit.tsh.contract.exception.ForbiddenOperationException;
import tn.esprit.tsh.contract.repository.ContratBailRepository;
import tn.esprit.tsh.contract.repository.PaiementRepository;
import tn.esprit.tsh.contract.repository.RecuPaiementRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaiementServiceImplTest {

    @Mock
    private PaiementRepository paiementRepository;

    @Mock
    private ContratBailRepository contratRepository;

    @Mock
    private RecuPaiementRepository recuRepository;

    @Mock
    private PdfGeneratorService pdfGeneratorService;

    @Mock
    private DocumentStorageService documentStorageService;

    @Mock
    private ContractEventProducer eventProducer;

    private PaiementServiceImpl paiementService;

    private final UUID contratId = UUID.randomUUID();
    private final UUID locataireId = UUID.randomUUID();
    private final UUID proprietaireId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        paiementService = new PaiementServiceImpl(
                paiementRepository,
                contratRepository,
                recuRepository,
                pdfGeneratorService,
                documentStorageService,
                eventProducer,
                "secret-test", PaiementServiceImpl.Mode.WEBHOOK, null, null
        );
    }

    @Test
    void initierPaiementByTenantCreatesPendingPayment() {
        ContratBail contrat = ContratBail.builder()
                .depotGarantie(new BigDecimal("620.000"))
                .id(contratId)
                .locataireId(locataireId)
                .proprietaireId(proprietaireId)
                .statut(StatutContrat.ACTIF)
                .build();
        when(contratRepository.findForPaymentById(contratId)).thenReturn(Optional.of(contrat));
        when(paiementRepository.findByReferenceTransaction("TX-1")).thenReturn(Optional.empty());
        when(paiementRepository.save(any(Paiement.class))).thenAnswer(inv -> {
            Paiement p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });

        PaiementResponse response = paiementService.initierPaiement(
                new PaiementInitRequest(contratId, TypePaiement.DEPOT_GARANTIE, new BigDecimal("620.000"), "TX-1"),
                locataireId,
                false
        );

        assertThat(response.statut()).isEqualTo(StatutPaiement.EN_ATTENTE);
        assertThat(response.payeurId()).isEqualTo(locataireId);
        assertThat(response.destinataireId()).isEqualTo(proprietaireId);
        verify(eventProducer).publierEvenement("PAYMENT_INITIATED", response.id(), locataireId);
    }

    @Test
    void initierPaiementByLandlordIsForbidden() {
        ContratBail contrat = ContratBail.builder()
                .id(contratId)
                .locataireId(locataireId)
                .proprietaireId(proprietaireId)
                .statut(StatutContrat.ACTIF)
                .build();
        when(contratRepository.findForPaymentById(contratId)).thenReturn(Optional.of(contrat));

        assertThatThrownBy(() -> paiementService.initierPaiement(
                new PaiementInitRequest(contratId, TypePaiement.LOYER, new BigDecimal("620.000"), null),
                proprietaireId,
                false
        )).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void simulationReserveeAuPayeurEtAuModeDeCreation() {
        var simulation = new PaiementServiceImpl(paiementRepository, contratRepository, recuRepository,
                pdfGeneratorService, documentStorageService, eventProducer, "", PaiementServiceImpl.Mode.SIMULATION, null, null);
        UUID id = UUID.randomUUID();
        Paiement paiement = Paiement.builder().id(id).payeurId(locataireId)
                .statut(StatutPaiement.EN_ATTENTE).modePaiement("SIMULATION").build();
        when(paiementRepository.findForUpdateById(id)).thenReturn(Optional.of(paiement));
        assertThatThrownBy(() -> simulation.simuler(id, proprietaireId, StatutPaiement.VALIDE))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> paiementService.simuler(id, locataireId, StatutPaiement.VALIDE))
                .isInstanceOf(ForbiddenOperationException.class);
        paiement.setModePaiement("KONNECT");
        assertThatThrownBy(() -> simulation.simuler(id, locataireId, StatutPaiement.VALIDE))
                .isInstanceOf(ForbiddenOperationException.class);
        verify(paiementRepository, never()).save(any());
    }

    @Test
    void passageAStripePermetSeulementAuPayeurDeCloturerUneSimulation() {
        var stripe = new PaiementServiceImpl(paiementRepository, contratRepository, recuRepository,
                pdfGeneratorService, documentStorageService, eventProducer, "", PaiementServiceImpl.Mode.STRIPE, null, null);
        UUID id = UUID.randomUUID();
        Paiement paiement = Paiement.builder().id(id).payeurId(locataireId).destinataireId(proprietaireId)
                .statut(StatutPaiement.EN_ATTENTE).modePaiement("SIMULATION").build();
        when(paiementRepository.findForUpdateById(id)).thenReturn(Optional.of(paiement));
        when(paiementRepository.findById(id)).thenReturn(Optional.of(paiement));
        when(paiementRepository.save(paiement)).thenReturn(paiement);

        assertThat(stripe.getPaiement(id, locataireId, false).simulationACloturer()).isTrue();
        assertThat(stripe.getPaiement(id, proprietaireId, false).simulationACloturer()).isFalse();
        assertThatThrownBy(() -> stripe.simuler(id, proprietaireId, StatutPaiement.ECHOUE))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> stripe.simuler(id, locataireId, StatutPaiement.VALIDE))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> stripe.actualiserPrestataire(id, locataireId))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThat(paiement.getStatut()).isEqualTo(StatutPaiement.EN_ATTENTE);

        assertThat(stripe.simuler(id, locataireId, StatutPaiement.ECHOUE).statut()).isEqualTo(StatutPaiement.ECHOUE);
        assertThat(stripe.simuler(id, locataireId, StatutPaiement.ECHOUE).statut()).isEqualTo(StatutPaiement.ECHOUE);
        assertThat(stripe.getPaiement(id, locataireId, false).simulationACloturer()).isFalse();
        verify(paiementRepository).save(paiement);
        verify(eventProducer).publierEvenement("PAYMENT_FAILED", id, locataireId);
        verify(recuRepository, never()).save(any());
    }

    @Test
    void unPaiementStripeNePeutPasEtreRefuseParSimulation() {
        var stripe = new PaiementServiceImpl(paiementRepository, contratRepository, recuRepository,
                pdfGeneratorService, documentStorageService, eventProducer, "", PaiementServiceImpl.Mode.STRIPE, null, null);
        UUID id = UUID.randomUUID();
        Paiement paiement = Paiement.builder().id(id).payeurId(locataireId)
                .statut(StatutPaiement.EN_ATTENTE).modePaiement("STRIPE").build();
        when(paiementRepository.findForUpdateById(id)).thenReturn(Optional.of(paiement));
        assertThatThrownBy(() -> stripe.simuler(id, locataireId, StatutPaiement.ECHOUE))
                .isInstanceOf(ForbiddenOperationException.class);
        verify(paiementRepository, never()).save(any());
    }

    @Test
    void webhookValidatesPaymentAndGeneratesReceipt() {
        UUID paiementId = UUID.randomUUID();
        Paiement paiement = Paiement.builder()
                .id(paiementId)
                .contratId(contratId)
                .payeurId(locataireId)
                .destinataireId(proprietaireId)
                .montant(new BigDecimal("620.000"))
                .typePaiement(TypePaiement.LOYER)
                .referenceTransaction("TX-OK")
                .datePaiement(LocalDateTime.now())
                .statut(StatutPaiement.EN_ATTENTE)
                .build();

        when(paiementRepository.findByReferenceTransaction("TX-OK")).thenReturn(Optional.of(paiement));
        when(paiementRepository.save(any(Paiement.class))).thenAnswer(inv -> inv.getArgument(0));
        when(recuRepository.findByPaiementId(paiementId)).thenReturn(Optional.empty());
        when(pdfGeneratorService.genererRecuPdf(any(), any())).thenReturn(new byte[]{1, 2, 3});
        when(documentStorageService.uploadPdf(anyString(), any(byte[].class)))
                .thenReturn("http://localhost:9000/tsh-contracts/recus/" + paiementId + "/recu.pdf");
        when(recuRepository.save(any(RecuPaiement.class))).thenAnswer(inv -> {
            RecuPaiement r = inv.getArgument(0);
            r.setId(UUID.randomUUID());
            return r;
        });

        PaiementResponse response = paiementService.traiterWebhook(
                new PaiementWebhookRequest("TX-OK", StatutPaiement.VALIDE),
                "secret-test"
        );

        assertThat(response.statut()).isEqualTo(StatutPaiement.VALIDE);
        assertThat(response.recu()).isNotNull();
        assertThat(response.recu().numeroRecu()).startsWith("REC-");
        verify(eventProducer).publierEvenement("PAYMENT_VALIDATED", paiementId, proprietaireId);
    }

    @Test
    void webhookIsIdempotentWhenAlreadyValidated() {
        UUID paiementId = UUID.randomUUID();
        Paiement alreadyValid = Paiement.builder()
                .id(paiementId)
                .contratId(contratId)
                .payeurId(locataireId)
                .destinataireId(proprietaireId)
                .montant(new BigDecimal("620.000"))
                .typePaiement(TypePaiement.LOYER)
                .referenceTransaction("TX-DUP")
                .datePaiement(LocalDateTime.now())
                .statut(StatutPaiement.VALIDE)
                .build();
        RecuPaiement existingReceipt = RecuPaiement.builder()
                .id(UUID.randomUUID())
                .paiementId(paiementId)
                .numeroRecu("REC-2026-AABBCCDD")
                .urlPdfMinio("http://localhost:9000/tsh-contracts/recus/" + paiementId + "/recu.pdf")
                .dateGeneration(LocalDate.now())
                .build();

        when(paiementRepository.findByReferenceTransaction("TX-DUP")).thenReturn(Optional.of(alreadyValid));
        when(recuRepository.findByPaiementId(paiementId)).thenReturn(Optional.of(existingReceipt));

        PaiementResponse response = paiementService.traiterWebhook(
                new PaiementWebhookRequest("TX-DUP", StatutPaiement.VALIDE),
                "secret-test"
        );

        assertThat(response.recu().id()).isEqualTo(existingReceipt.getId());
        verify(paiementRepository, never()).save(any());
        verify(documentStorageService, never()).uploadPdf(anyString(), any());
    }

    @Test
    void webhookRejectsInvalidSecret() {
        assertThatThrownBy(() -> paiementService.traiterWebhook(
                new PaiementWebhookRequest("TX-1", StatutPaiement.VALIDE),
                "bad-secret"
        )).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void listerHistoriquePaiementsReturnsUserPayments() {
        UUID paiementId = UUID.randomUUID();
        Paiement p = Paiement.builder()
                .id(paiementId)
                .contratId(contratId)
                .payeurId(locataireId)
                .destinataireId(proprietaireId)
                .montant(new BigDecimal("620.000"))
                .typePaiement(TypePaiement.LOYER)
                .referenceTransaction("TX-HIST")
                .datePaiement(LocalDateTime.now())
                .statut(StatutPaiement.VALIDE)
                .build();

        when(paiementRepository.findByPayeurIdOrDestinataireIdOrderByDatePaiementDesc(proprietaireId, proprietaireId))
                .thenReturn(List.of(p));
        when(recuRepository.findByPaiementId(paiementId)).thenReturn(Optional.empty());

        List<PaiementResponse> history = paiementService.listerHistoriquePaiements(proprietaireId, null, false);

        assertThat(history).hasSize(1);
        assertThat(history.get(0).referenceTransaction()).isEqualTo("TX-HIST");
    }
}
