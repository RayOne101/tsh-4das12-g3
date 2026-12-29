package tn.esprit.tsh.marketplace.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record MessageResponse(
        UUID id,
        UUID annonceId,
        String annonceTitre,
        UUID expediteurId,
        String expediteurNom,
        UUID destinataireId,
        String destinataireNom,
        String contenu,
        LocalDateTime dateEnvoi
) {
}
