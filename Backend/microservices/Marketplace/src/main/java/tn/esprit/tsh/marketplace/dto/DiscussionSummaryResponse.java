package tn.esprit.tsh.marketplace.dto;

import tn.esprit.tsh.marketplace.entity.TypeOffre;

import java.time.LocalDateTime;
import java.util.UUID;

public record DiscussionSummaryResponse(
        UUID annonceId,
        String annonceTitre,
        String annoncePhotoUrl,
        TypeOffre typeOffre,
        UUID interlocuteurId,
        String interlocuteurNom,
        String dernierMessage,
        LocalDateTime dateDernierMessage,
        boolean jeSuisVendeur
) {
}
