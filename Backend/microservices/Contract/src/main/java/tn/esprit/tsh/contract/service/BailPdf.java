package tn.esprit.tsh.contract.service;

import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField;
import tn.esprit.tsh.contract.entity.ContratBail;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

/** Une instance par génération. Les coordonnées sont mesurées depuis le haut de la feuille A4. */
final class BailPdf {
    private static final Color ENCRE = new Color(26, 49, 53);
    private static final Color VERT = new Color(17, 101, 88);
    private static final Color GRIS = new Color(77, 98, 105);
    private static final Color TRAIT = new Color(169, 190, 186);
    private static final Color FOND = new Color(235, 245, 241);
    private static final float H = PDRectangle.A4.getHeight();
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final PDType1Font normal = new PDType1Font(FontName.HELVETICA);
    private final PDType1Font gras = new PDType1Font(FontName.HELVETICA_BOLD);
    private final PDType1Font titre = new PDType1Font(FontName.TIMES_BOLD);
    private final ContratBail bail;
    private final PDDocument doc;
    private final PDAcroForm formulaire;
    private PDPage page;
    private PDPageContentStream dessin;

    private BailPdf(PDDocument doc, ContratBail bail) {
        this.doc = doc;
        this.bail = bail;
        formulaire = new PDAcroForm(doc);
        doc.getDocumentCatalog().setAcroForm(formulaire);
        PDResources ressources = new PDResources();
        ressources.put(COSName.getPDFName("Helv"), normal);
        formulaire.setDefaultResources(ressources);
        formulaire.setDefaultAppearance("/Helv 0 Tf 0.10 0.19 0.21 rg");
        doc.getDocumentInformation().setTitle("Bail d'habitation étudiant - " + bail.getId());
        doc.getDocumentInformation().setAuthor("Trusted Student Housing");
    }

    static byte[] generer(ContratBail bail) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            BailPdf pdf = new BailPdf(doc, bail);
            pdf.feuille(1);
            pdf.feuille(2);
            doc.save(bytes);
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de générer le bail PDF", e);
        }
    }

    private void feuille(int numero) throws IOException {
        page = new PDPage(PDRectangle.A4);
        doc.addPage(page);
        try (PDPageContentStream flux = new PDPageContentStream(doc, page)) {
            dessin = flux;
            fond(42, 31, 45, 24, VERT);
            texte(50, 48, gras, 13, Color.WHITE, "TSH");
            texte(97, 47, gras, 10, ENCRE, "Trusted Student Housing");
            texte(393, 47, gras, 9, VERT, "BAIL  /  " + bail.getId().toString().substring(0, 8).toUpperCase(Locale.ROOT));
            texte(522, 47, gras, 9, ENCRE, numero + " / 2");
            ligne(42, 66, 511);
            texte(42, 103, titre, 26, ENCRE, numero == 1 ? "Contrat de bail étudiant" : "Conditions et signatures");
            ligne(42, 785, 511);
            texte(42, 802, normal, 8, GRIS, "Référence TSH   " + bail.getId());
            texte(365, 802, normal, 8, GRIS, "Signatures sur papier en deuxième page.");
            if (numero == 1) conditionsParticulieres();
            else engagements();
        }
    }

    private void conditionsParticulieres() throws IOException {
        texte(42, 124, normal, 10, GRIS, "Location à usage d'habitation en Tunisie");
        fond(42, 143, 511, 62, FOND);
        montant(54, "PÉRIODE DU BAIL", DATE.format(bail.getDateDebut()) + " au " + DATE.format(bail.getDateFin()));
        montant(240, "LOYER MENSUEL", bail.getLoyerMensuel().setScale(3).toPlainString() + " TND");
        montant(400, "DÉPÔT DE GARANTIE", bail.getDepotGarantie().setScale(3).toPlainString() + " TND");
        article(235, "01", "Parties au contrat");
        partie(42, "bailleur", "Le bailleur", bail.getProprietaireId(), bail.getNomProprietaire(), bail.getTelephoneProprietaire());
        partie(307, "locataire", "Le locataire", bail.getLocataireId(), bail.getNomLocataire(), bail.getTelephoneLocataire());
        article(463, "02", "Désignation du logement");
        champ("adresseLogement", "Adresse complète, étage et numéro du logement", 42, 484, 511);
        champ("description", "Type de bien, pièces, mobilier et dépendances", 42, 526, 511);
        if (bail.getAdresseLogement() != null) {
            preremplir("adresseLogement", bail.getAdresseLogement());
            String type = switch (bail.getTypeLogement()) {
                case "APARTMENT" -> "Appartement";
                case "HOUSE" -> "Maison";
                case "STUDIO" -> "Studio";
                default -> "Logement";
            };
            preremplir("description", type + " - " + bail.getTitreLogement());
        }
        texte(42, 565, normal, 8, GRIS, "Référence du logement sur TSH    " + bail.getLogementId());
        article(599, "03", "Durée, loyer et charges");
        texte(42, 621, normal, 10, ENCRE, "Le bail est conclu pour la période indiquée ci-dessus. Le locataire s'engage à régler le loyer");
        texte(42, 635, normal, 10, ENCRE, "chaque mois selon les modalités convenues ci-dessous. Le bailleur remet un justificatif à chaque règlement.");
        champ("echeance", "Jour de paiement chaque mois", 42, 660, 173);
        champ("reglement", "Mode et lieu de règlement", 233, 660, 320);
        champ("charges", "Charges comprises et répartition des frais (eau, électricité, syndic, etc.)", 42, 706, 511);
        texte(42, 768, normal, 9, GRIS, "Compléter les deux pages et les imprimer. Attendre d'être devant l'agent municipal pour signer.");
    }

    private void partie(int x, String cle, String role, UUID id, String nom, String telephone) throws IOException {
        texte(x, 260, gras, 11, ENCRE, role);
        champ(cle + "Nom", "Nom et prénom", x, 279, 246);
        champ(cle + "Identite", "Pièce d'identité (type et numéro)", x, 319, 246);
        champ(cle + "Adresse", "Adresse de correspondance", x, 359, 246);
        champ(cle + "Telephone", "Téléphone", x, 399, 246);
        if (nom != null) preremplir(cle + "Nom", nom);
        if (telephone != null) preremplir(cle + "Telephone", telephone);
        texte(x, 437, normal, 8, GRIS, "Compte TSH    " + id);
    }

    private void engagements() throws IOException {
        article(134, "04", "Remise des lieux et entretien");
        paragraphe(153, "Le bailleur remet les clés et un logement en état de servir à l'usage convenu. Il assure au locataire une",
                "jouissance paisible des lieux et prend en charge les réparations qui lui incombent.",
                "Le locataire prend soin du logement, respecte le voisinage et signale rapidement les dégradations.",
                "Les parties établissent ensemble un état des lieux à l'entrée et à la sortie et en conservent un exemplaire.");
        article(222, "05", "Dépôt de garantie et restitution");
        paragraphe(241, "Le dépôt indiqué en première page garantit les obligations du locataire. Son inscription au bail ne constitue",
                "pas une preuve de versement. À la restitution des clés, les parties comparent les états des lieux.",
                "Le bailleur restitue le solde du dépôt après déduction des sommes dues et justifiées, hors usure normale.");
        champ("restitution", "Délai et modalités de restitution du dépôt", 42, 286, 511);
        article(335, "06", "Fin du bail et renouvellement");
        paragraphe(353, "Les parties conviennent par écrit des conditions de renouvellement ou de départ anticipé, dans le respect",
                "du droit tunisien applicable. Au départ, le locataire libère le logement et restitue toutes les clés.");
        champ("preavis", "Préavis, mode de notification et conditions convenues", 42, 385, 511);
        article(434, "07", "Annexes et accords particuliers");
        champ("annexes", "Documents joints (état des lieux, inventaire, relevés des compteurs, etc.)", 42, 452, 511);
        champ("accords", "Conditions complémentaires convenues entre les parties", 42, 490, 511);
        article(539, "08", "Accord des parties");
        texte(42, 557, normal, 10, ENCRE, "Les parties déclarent avoir lu et accepté le bail et ses annexes. Chacune conserve un exemplaire signé.");
        champ("lieu", "Fait à", 42, 576, 246);
        champ("dateSignature", "Le (jour / mois / année)", 307, 576, 246);
        signature(610, "Signature du bailleur");
        signature(699, "Signature du locataire");
        texte(307, 620, gras, 9, GRIS, "Espace réservé à la municipalité pour la");
        texte(307, 633, gras, 9, GRIS, "légalisation des signatures et les cachets");
        dessin.setStrokingColor(TRAIT);
        dessin.setLineWidth(0.6f);
        dessin.addRect(307, H - 775, 246, 134);
        dessin.stroke();
    }

    private void paragraphe(int y, String... lignes) throws IOException {
        for (String l : lignes) {
            texte(42, y, normal, 10, ENCRE, l);
            y += 14;
        }
    }

    private void signature(int y, String libelle) throws IOException {
        fond(42, y, 246, 76, FOND);
        texte(52, y + 15, gras, 9, VERT, libelle);
    }

    private void montant(int x, String libelle, String valeur) throws IOException {
        texte(x, 164, gras, 8, VERT, libelle);
        texte(x, 187, gras, 12, ENCRE, valeur);
    }

    private void article(int y, String numero, String libelle) throws IOException {
        texte(42, y, gras, 10, VERT, numero);
        texte(68, y, titre, 16, ENCRE, libelle);
    }

    private void champ(String nom, String libelle, int x, int y, int largeur) throws IOException {
        texte(x, y, normal, 9, GRIS, libelle);
        ligne(x, y + 24, largeur);
        PDTextField champ = new PDTextField(formulaire);
        champ.setPartialName(nom);
        champ.setAlternateFieldName(libelle);
        champ.setMaxLen(largeur / 5);
        champ.setDoNotScroll(true);
        formulaire.getFields().add(champ);
        var widget = champ.getWidgets().get(0);
        widget.setRectangle(new PDRectangle(x, H - y - 23, largeur, 20));
        widget.setPage(page);
        widget.setPrinted(true);
        page.getAnnotations().add(widget);
        champ.setValue("");
    }

    private void preremplir(String nom, String valeur) throws IOException {
        var champ = (PDTextField) formulaire.getField(nom);
        String contenu = valeur.replaceAll("\\s+", " ").trim();
        champ.setMaxLen(Math.max(champ.getMaxLen(), contenu.length()));
        champ.setMultiline(contenu.length() > 100);
        try {
            champ.setValue(contenu);
        } catch (IllegalArgumentException ex) {
            // Les lecteurs PDF peuvent afficher les caractères absents d'Helvetica.
            champ.getCOSObject().setString(COSName.V, contenu);
            champ.getWidgets().get(0).getCOSObject().removeItem(COSName.AP);
            formulaire.setNeedAppearances(true);
        }
    }

    private void texte(float x, float y, PDType1Font police, float taille, Color couleur, String valeur) throws IOException {
        dessin.beginText();
        dessin.setNonStrokingColor(couleur);
        dessin.setFont(police, taille);
        dessin.newLineAtOffset(x, H - y);
        dessin.showText(valeur);
        dessin.endText();
    }

    private void ligne(int x, int y, int largeur) throws IOException {
        dessin.setStrokingColor(TRAIT);
        dessin.setLineWidth(0.6f);
        dessin.moveTo(x, H - y);
        dessin.lineTo(x + largeur, H - y);
        dessin.stroke();
    }

    private void fond(int x, int y, int largeur, int hauteur, Color couleur) throws IOException {
        dessin.setNonStrokingColor(couleur);
        dessin.addRect(x, H - y - hauteur, largeur, hauteur);
        dessin.fill();
    }
}
