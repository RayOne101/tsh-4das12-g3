package tn.esprit.tsh.marketplace.mapper;

import tn.esprit.tsh.marketplace.dto.NotificationResponse;
import tn.esprit.tsh.marketplace.entity.NotificationMeuble;

public final class NotificationMapper {

    private NotificationMapper() {
    }

    public static NotificationResponse toResponse(NotificationMeuble n) {
        if (n == null) {
            return null;
        }
        return new NotificationResponse(
                n.getId(),
                n.getDestinataireId(),
                n.getActeurId(),
                n.getActeurNom(),
                n.getAnnonceId(),
                n.getAnnonceTitre(),
                n.getType(),
                n.getTitre(),
                n.getMessage(),
                n.isLue(),
                n.getDateCreation());
    }
}
