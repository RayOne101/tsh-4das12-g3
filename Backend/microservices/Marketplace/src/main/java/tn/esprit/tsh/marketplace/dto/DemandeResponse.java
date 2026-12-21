package tn.esprit.tsh.marketplace.dto;

import tn.esprit.tsh.marketplace.entity.StatutDemande;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record DemandeResponse(
        UUID id,
        UUID annonceId,
        String annonceTitre,
        String annoncePhotoUrl,
        UUID vendeurId,
        String vendeurNom,
        UUID demandeurId,
        String demandeurNom,
        BigDecimal prixPropose,
        String message,
        StatutDemande statut,
        LocalDateTime dateCreation
) {
}
