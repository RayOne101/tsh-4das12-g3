package tn.esprit.tsh.contract.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Service;
import tn.esprit.tsh.contract.entity.ContratBail;
import tn.esprit.tsh.contract.entity.Paiement;
import tn.esprit.tsh.contract.entity.RecuPaiement;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Genere les documents PDF officiels (contrats de bail et recus de paiement) avec Apache PDFBox.
 */
@Service
public class PdfGeneratorService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public byte[] genererContratPdf(ContratBail contrat) {
        List<String> lignes = List.of(
                "Reference contrat : " + contrat.getId(),
                "Statut : " + contrat.getStatut(),
                "Logement (UUID) : " + contrat.getLogementId(),
                "Proprietaire (UUID) : " + contrat.getProprietaireId(),
                "Locataire (UUID) : " + contrat.getLocataireId(),
                "Periode du bail : du " + DATE_FMT.format(contrat.getDateDebut())
                        + " au " + DATE_FMT.format(contrat.getDateFin()),
                "Loyer mensuel : " + contrat.getLoyerMensuel().toPlainString() + " TND",
                "Depot de garantie : " + contrat.getDepotGarantie().toPlainString() + " TND",
                "Plateforme : Trusted Student Housing (TSH)",
                "Document genere automatiquement par MS-Contrats & Paiements."
        );
        return renderPdf("CONTRAT DE BAIL ETUDIANT - TSH", lignes);
    }

    public byte[] genererRecuPdf(Paiement paiement, RecuPaiement recu) {
        List<String> lignes = List.of(
                "Numero de recu : " + recu.getNumeroRecu(),
                "Date de generation : " + DATE_FMT.format(recu.getDateGeneration()),
                "Reference transaction : " + paiement.getReferenceTransaction(),
                "Contrat associe : " + paiement.getContratId(),
                "Payeur (UUID) : " + paiement.getPayeurId(),
                "Destinataire (UUID) : " + paiement.getDestinataireId(),
                "Type de paiement : " + paiement.getTypePaiement(),
                "Montant paye : " + paiement.getMontant().toPlainString() + " TND",
                "Date paiement : " + DATETIME_FMT.format(paiement.getDatePaiement()),
                "Statut : " + paiement.getStatut()
        );
        String titre = paiement.getModePaiement() == null
                ? "RECU DE PAIEMENT - TSH"
                : "RECU DE TEST - AUCUN DEBIT REEL";
        return renderPdf(titre, lignes);
    }

    private byte[] renderPdf(String titre, List<String> lignes) {
        try (PDDocument doc = new PDDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);

            PDType1Font titleFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDType1Font bodyFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float y = 770f;
                cs.beginText();
                cs.setFont(titleFont, 16);
                cs.newLineAtOffset(55f, y);
                cs.showText(titre);
                cs.endText();

                y -= 35f;
                for (String ligne : lignes) {
                    cs.beginText();
                    cs.setFont(bodyFont, 11);
                    cs.newLineAtOffset(55f, y);
                    cs.showText(ligne);
                    cs.endText();
                    y -= 22f;
                }
            }

            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Erreur lors de la generation du document PDF", e);
        }
    }
}
