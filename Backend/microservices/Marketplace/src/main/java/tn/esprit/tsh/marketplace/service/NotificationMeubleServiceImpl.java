package tn.esprit.tsh.marketplace.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.tsh.marketplace.dto.NotificationResponse;
import tn.esprit.tsh.marketplace.entity.NotificationMeuble;
import tn.esprit.tsh.marketplace.entity.TypeNotificationMeuble;
import tn.esprit.tsh.marketplace.exception.ResourceNotFoundException;
import tn.esprit.tsh.marketplace.mapper.NotificationMapper;
import tn.esprit.tsh.marketplace.repository.NotificationMeubleRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class NotificationMeubleServiceImpl implements INotificationMeubleService {

    private final NotificationMeubleRepository repository;

    public NotificationMeubleServiceImpl(NotificationMeubleRepository repository) {
        this.repository = repository;
    }

    @Override
    public NotificationResponse notifier(
            UUID destinataireId,
            UUID acteurId,
            String acteurNom,
            UUID annonceId,
            String annonceTitre,
            TypeNotificationMeuble type,
            String titre,
            String message,
            boolean dejaLue) {
        String safeActeurNom = (acteurNom == null || acteurNom.isBlank()) ? "Utilisateur TSH" : acteurNom.trim();
        String safeTitre = tronquer(titre, 150);
        String safeMessage = tronquer(message, 500);
        String safeAnnonceTitre = annonceTitre == null ? null : tronquer(annonceTitre, 150);

        NotificationMeuble notification = NotificationMeuble.builder()
                .destinataireId(destinataireId)
                .acteurId(acteurId)
                .acteurNom(safeActeurNom)
                .annonceId(annonceId)
                .annonceTitre(safeAnnonceTitre)
                .type(type)
                .titre(safeTitre)
                .message(safeMessage)
                .lue(dejaLue)
                .dateCreation(LocalDateTime.now())
                .build();
        return NotificationMapper.toResponse(repository.save(notification));
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificationResponse> lister(UUID userId) {
        return repository.findTop30ByDestinataireIdOrderByDateCreationDesc(userId).stream()
                .map(NotificationMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long compterNonLues(UUID userId) {
        return repository.countByDestinataireIdAndLueFalse(userId);
    }

    @Override
    public NotificationResponse marquerLue(UUID notificationId, UUID userId) {
        NotificationMeuble notification = repository.findByIdAndDestinataireId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", notificationId));
        if (!notification.isLue()) {
            notification.setLue(true);
            notification = repository.save(notification);
        }
        return NotificationMapper.toResponse(notification);
    }

    @Override
    public int marquerToutesLues(UUID userId) {
        List<NotificationMeuble> nonLues = repository.findByDestinataireIdAndLueFalse(userId);
        if (nonLues.isEmpty()) {
            return 0;
        }
        nonLues.forEach(n -> n.setLue(true));
        repository.saveAll(nonLues);
        return nonLues.size();
    }

    private static String tronquer(String value, int max) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max - 3) + "...";
    }
}
