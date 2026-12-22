package tn.esprit.tsh.marketplace.dto;

import tn.esprit.tsh.marketplace.entity.MethodePaiement;
import tn.esprit.tsh.marketplace.entity.StatutPaiement;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record PaiementResponse(
        UUID id,
        UUID annonceId,
        String annonceTitre,
        String annoncePhotoUrl,
        UUID vendeurId,
        String vendeurNom,
        UUID acheteurId,
        String acheteurNom,
        BigDecimal montant,
        MethodePaiement methode,
        String referenceTransaction,
        String carteMasquee,
        String adresseLivraison,
        StatutPaiement statut,
        LocalDateTime datePaiement
) {
}
