package tn.esprit.tsh.contract.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.tsh.contract.dto.ContratCreateRequest;
import tn.esprit.tsh.contract.dto.ContratResponse;
import tn.esprit.tsh.contract.entity.ContratBail;
import tn.esprit.tsh.contract.entity.StatutContrat;
import tn.esprit.tsh.contract.exception.ConflictException;
import tn.esprit.tsh.contract.exception.ForbiddenOperationException;
import tn.esprit.tsh.contract.exception.ResourceNotFoundException;
import tn.esprit.tsh.contract.repository.ContratBailRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContratServiceImplTest {

    @Mock
    private ContratBailRepository contratRepository;

    @Mock
    private PdfGeneratorService pdfGeneratorService;

    @Mock
    private DocumentStorageService documentStorageService;

    @Mock
    private ContractEventProducer eventProducer;

    @Mock
    private HousingClient housing;

    @Mock
    private ProfilClient profils;
    @Mock
    private tn.esprit.tsh.contract.repository.PaiementRepository paiements;
    private ContratServiceImpl contratService;

    private final UUID logementId = UUID.randomUUID();
    private final UUID locataireId = UUID.randomUUID();
    private final UUID proprietaireId = UUID.randomUUID();
    private final UUID strangerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(profils.courant(any())).thenReturn(new ProfilClient.Profil("Test", null));
        contratService = new ContratServiceImpl(
                contratRepository,
                pdfGeneratorService,
                documentStorageService,
                eventProducer, housing, profils, paiements
        );
    }

    private void annonceDisponible() {
        when(housing.charger(logementId)).thenReturn(new HousingClient.Logement(logementId, proprietaireId,
                "Studio", "La Marsa", "STUDIO", new BigDecimal("620"), new BigDecimal("620"), true));
    }

    @Test
    void creerContratSavesDraftAndPublishesKafkaEvent() {
        annonceDisponible();
        ContratCreateRequest request = new ContratCreateRequest(
                logementId,
                locataireId,
                proprietaireId,
                new BigDecimal("620.000"),
                new BigDecimal("620.000"),
                LocalDate.of(2026, 9, 1),
                LocalDate.of(2027, 6, 30)
        );
        when(contratRepository.save(any(ContratBail.class))).thenAnswer(inv -> {
            ContratBail c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });

        ContratResponse response = contratService.creerContrat(request, locataireId, false);

        assertThat(response.id()).isNotNull();
        assertThat(response.statut()).isEqualTo(StatutContrat.BROUILLON);
        verify(eventProducer).publierEvenement(eq("CONTRACT_CREATED"), eq(response.id()), eq(proprietaireId));
    }

    @Test
    void creerContratRejectsNonParticipantAndInvalidDates() {
        annonceDisponible();
        ContratCreateRequest request = new ContratCreateRequest(
                logementId, locataireId, proprietaireId,
                new BigDecimal("620.000"), new BigDecimal("620.000"),
                LocalDate.of(2026, 9, 1), LocalDate.of(2027, 6, 30)
        );
        assertThatThrownBy(() -> contratService.creerContrat(request, strangerId, false))
                .isInstanceOf(ForbiddenOperationException.class);

        ContratCreateRequest badDates = new ContratCreateRequest(
                logementId, locataireId, proprietaireId,
                new BigDecimal("620.000"), new BigDecimal("620.000"),
                LocalDate.of(2027, 6, 30), LocalDate.of(2026, 9, 1)
        );
        assertThatThrownBy(() -> contratService.creerContrat(badDates, locataireId, false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void genererEtArchiverPdfUploadsToMinioAndActivatesDraft() {
        UUID contratId = UUID.randomUUID();
        ContratBail contrat = ContratBail.builder()
                .id(contratId)
                .logementId(logementId)
                .locataireId(locataireId)
                .proprietaireId(proprietaireId)
                .loyerMensuel(new BigDecimal("620.000"))
                .depotGarantie(new BigDecimal("620.000"))
                .dateDebut(LocalDate.of(2026, 9, 1))
                .dateFin(LocalDate.of(2027, 6, 30))
                .statut(StatutContrat.BROUILLON)
                .build();

        annonceDisponible();
        when(contratRepository.verrouillerLogement(contratId)).thenReturn(java.util.List.of(contrat));
        when(pdfGeneratorService.genererContratPdf(contrat)).thenReturn(new byte[]{1, 2, 3});
        when(documentStorageService.uploadPdf(eq("contrats/" + contratId + "/bail.pdf"), any(byte[].class)))
                .thenReturn("http://localhost:9000/tsh-contracts/contrats/" + contratId + "/bail.pdf");
        when(contratRepository.save(any(ContratBail.class))).thenAnswer(inv -> inv.getArgument(0));

        ContratResponse response = contratService.genererEtArchiverPdf(contratId, proprietaireId, false);

        assertThat(response.statut()).isEqualTo(StatutContrat.ACTIF);
        assertThat(response.urlPdfMinio()).endsWith("/contrats/" + contratId + "/bail.pdf");
        verify(eventProducer).publierEvenement("CONTRACT_PDF_GENERATED", contratId, locataireId);
    }

    @Test
    void genererPdfOnClosedContractThrowsConflict() {
        UUID contratId = UUID.randomUUID();
        ContratBail closed = ContratBail.builder()
                .id(contratId)
                .locataireId(locataireId)
                .proprietaireId(proprietaireId)
                .statut(StatutContrat.CLOTURE)
                .build();
        when(contratRepository.verrouillerLogement(contratId)).thenReturn(java.util.List.of(closed));

        assertThatThrownBy(() -> contratService.genererEtArchiverPdf(contratId, proprietaireId, false))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void telechargerDocumentWithoutGeneratedPdfThrowsNotFound() {
        UUID contratId = UUID.randomUUID();
        ContratBail draft = ContratBail.builder()
                .id(contratId)
                .locataireId(locataireId)
                .proprietaireId(proprietaireId)
                .statut(StatutContrat.BROUILLON)
                .build();
        when(contratRepository.findById(contratId)).thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> contratService.telechargerDocumentPdf(contratId, locataireId, false))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
