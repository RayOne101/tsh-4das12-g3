package tn.esprit.tsh.marketplace.dto;

import tn.esprit.tsh.marketplace.entity.TypeNotificationMeuble;

import java.time.LocalDateTime;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        UUID destinataireId,
        UUID acteurId,
        String acteurNom,
        UUID annonceId,
        String annonceTitre,
        TypeNotificationMeuble type,
        String titre,
        String message,
        boolean lue,
        LocalDateTime dateCreation
) {
}
