package tn.esprit.tsh.marketplace.service;

import tn.esprit.tsh.marketplace.dto.NotificationResponse;
import tn.esprit.tsh.marketplace.entity.TypeNotificationMeuble;

import java.util.List;
import java.util.UUID;

public interface INotificationMeubleService {

    NotificationResponse notifier(
            UUID destinataireId,
            UUID acteurId,
            String acteurNom,
            UUID annonceId,
            String annonceTitre,
            TypeNotificationMeuble type,
            String titre,
            String message,
            boolean dejaLue);

    List<NotificationResponse> lister(UUID userId);

    long compterNonLues(UUID userId);

    NotificationResponse marquerLue(UUID notificationId, UUID userId);

    int marquerToutesLues(UUID userId);
}
