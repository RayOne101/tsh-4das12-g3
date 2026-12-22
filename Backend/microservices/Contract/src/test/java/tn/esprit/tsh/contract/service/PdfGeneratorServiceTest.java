package tn.esprit.tsh.contract.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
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
    void bailRemplissableSurDeuxPages() throws Exception {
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
        try (var doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getNumberOfPages()).isEqualTo(2);
            assertThat(new PDFTextStripper().getText(doc)).contains("01/09/2026 au 30/06/2027",
                    "Signature du bailleur", "Signature du locataire", contrat.getId().toString());
            var form = doc.getDocumentCatalog().getAcroForm();
            assertThat(form.getFields()).hasSize(17);
            for (var field : form.getFields()) {
                var widget = field.getWidgets().get(0);
                assertThat(widget.isPrinted()).isTrue();
                assertThat(widget.getPage().getAnnotations()).extracting(a -> a.getCOSObject())
                        .contains(widget.getCOSObject());
            }
            form.getField("locataireNom").setValue("Inès Test");
            var copie = new java.io.ByteArrayOutputStream();
            doc.save(copie);
            try (var relu = Loader.loadPDF(copie.toByteArray())) {
                var nom = relu.getDocumentCatalog().getAcroForm().getField("locataireNom");
                assertThat(nom.getValueAsString()).isEqualTo("Inès Test");
                assertThat(nom.getWidgets().get(0).getNormalAppearanceStream().getCOSObject().getLength()).isPositive();
            }
        }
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
