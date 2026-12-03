package tn.esprit.tsh.contract.service;

import org.junit.jupiter.api.Test;
import tn.esprit.tsh.contract.entity.*;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PdfGeneratorServiceTest {

    private final PdfGeneratorService pdfGeneratorService = new PdfGeneratorService();

    @Test
    void genererContratPdfProducesValidPdfHeader() {
        ContratBail contrat = ContratBail.builder()
                .id(UUID.randomUUID())
                .logementId(UUID.randomUUID())
                .locataireId(UUID.randomUUID())
                .proprietaireId(UUID.randomUUID())
                .loyerMensuel(new BigDecimal("620.000"))
                .depotGarantie(new BigDecimal("620.000"))
                .dateDebut(LocalDate.of(2026, 9, 1))
                .dateFin(LocalDate.of(2027, 6, 30))
                .statut(StatutContrat.ACTIF)
                .build();

        byte[] pdf = pdfGeneratorService.genererContratPdf(contrat);

        assertThat(pdf).isNotEmpty();
        assertThat(new String(pdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
    }

    @Test
    void genererRecuPdfProducesValidPdfHeader() {
        Paiement paiement = Paiement.builder()
                .id(UUID.randomUUID())
                .contratId(UUID.randomUUID())
                .payeurId(UUID.randomUUID())
                .destinataireId(UUID.randomUUID())
                .montant(new BigDecimal("620.000"))
                .typePaiement(TypePaiement.LOYER)
                .referenceTransaction("TX-1234567890AB")
                .datePaiement(LocalDateTime.of(2026, 11, 1, 10, 30))
                .statut(StatutPaiement.VALIDE)
                .build();

        RecuPaiement recu = RecuPaiement.builder()
                .id(UUID.randomUUID())
                .paiementId(paiement.getId())
                .numeroRecu("REC-2026-12345678")
                .dateGeneration(LocalDate.of(2026, 11, 1))
                .urlPdfMinio("recus/" + paiement.getId() + "/REC-2026-12345678.pdf")
                .build();

        byte[] pdf = pdfGeneratorService.genererRecuPdf(paiement, recu);

        assertThat(pdf).isNotEmpty();
        assertThat(new String(pdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
    }
}
