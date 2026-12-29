package tn.esprit.tsh.marketplace.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.marketplace.client.UserClient;
import tn.esprit.tsh.marketplace.dto.DiscussionSummaryResponse;
import tn.esprit.tsh.marketplace.dto.MessageRequest;
import tn.esprit.tsh.marketplace.dto.MessageResponse;
import tn.esprit.tsh.marketplace.dto.UserProfileDto;
import tn.esprit.tsh.marketplace.entity.AnnonceMeuble;
import tn.esprit.tsh.marketplace.entity.MessageMeuble;
import tn.esprit.tsh.marketplace.entity.StatutMeuble;
import tn.esprit.tsh.marketplace.entity.TypeNotificationMeuble;
import tn.esprit.tsh.marketplace.exception.ResourceNotFoundException;
import tn.esprit.tsh.marketplace.mapper.MessageMapper;
import tn.esprit.tsh.marketplace.repository.AnnonceMeubleRepository;
import tn.esprit.tsh.marketplace.repository.MessageMeubleRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class DiscussionMeubleServiceImpl implements IDiscussionMeubleService {

    private static final Logger log = LoggerFactory.getLogger(DiscussionMeubleServiceImpl.class);

    private final MessageMeubleRepository messageRepository;
    private final AnnonceMeubleRepository annonceRepository;
    private final UserClient userClient;
    private final MarketplaceEventProducer eventProducer;
    private final INotificationMeubleService notificationService;

    @Autowired
    public DiscussionMeubleServiceImpl(MessageMeubleRepository messageRepository,
                                       AnnonceMeubleRepository annonceRepository,
                                       @Autowired(required = false) UserClient userClient,
                                       @Autowired(required = false) MarketplaceEventProducer eventProducer,
                                       @Autowired(required = false) INotificationMeubleService notificationService) {
        this.messageRepository = messageRepository;
        this.annonceRepository = annonceRepository;
        this.userClient = userClient;
        this.eventProducer = eventProducer;
        this.notificationService = notificationService;
    }

    @Override
    public MessageResponse envoyer(UUID annonceId, UUID expediteurId, String expediteurNom, MessageRequest dto) {
        AnnonceMeuble annonce = annonceRepository.findById(annonceId)
                .filter(a -> a.getStatut() != StatutMeuble.RETIREE)
                .orElseThrow(() -> new ResourceNotFoundException("Annonce", annonceId));

        UUID destinataireId;
        String destinataireNom;

        if (annonce.getVendeurId().equals(expediteurId)) {
            if (dto.destinataireId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Precisez le destinataire de votre reponse");
            }
            if (dto.destinataireId().equals(expediteurId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Vous ne pouvez pas vous envoyer un message a vous-meme");
            }
            destinataireId = dto.destinataireId();
            if (!messageRepository.existsByAnnonceIdAndExpediteurIdAndDestinataireId(
                    annonceId, destinataireId, annonce.getVendeurId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Seul l'acheteur peut demarrer une discussion sur cette annonce");
            }
            destinataireNom = resoudreNomDestinataire(annonceId, expediteurId, destinataireId, dto.destinataireNom());
        } else {
            destinataireId = annonce.getVendeurId();
            destinataireNom = annonce.getVendeurNom();
        }

        String nomOfficiel = resoudreNomExpediteur(expediteurNom);
        MessageMeuble message = MessageMeuble.builder()
                .annonce(annonce)
                .expediteurId(expediteurId)
                .expediteurNom(nomOfficiel)
                .destinataireId(destinataireId)
                .destinataireNom(destinataireNom)
                .contenu(dto.contenu().trim())
                .dateEnvoi(LocalDateTime.now())
                .build();

        MessageMeuble saved = messageRepository.save(message);
        if (notificationService != null) {
            notificationService.notifier(
                    destinataireId,
                    expediteurId,
                    nomOfficiel,
                    annonceId,
                    annonce.getTitre(),
                    TypeNotificationMeuble.MESSAGE_RECU,
                    "Nouveau message reçu",
                    nomOfficiel + " : " + saved.getContenu(),
                    false);
            notificationService.notifier(
                    expediteurId,
                    expediteurId,
                    destinataireNom,
                    annonceId,
                    annonce.getTitre(),
                    TypeNotificationMeuble.MESSAGE_ENVOYE,
                    "Message envoyé",
                    "Message envoyé à " + destinataireNom + " pour « " + annonce.getTitre() + " »",
                    true);
        }
        if (eventProducer != null) {
            eventProducer.publierEvenement(
                    "MESSAGE_ENVOYE",
                    String.valueOf(annonceId),
                    nomOfficiel + "->" + destinataireNom);
        }
        return MessageMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MessageResponse> listerConversation(UUID annonceId, UUID currentUserId, UUID interlocuteurId) {
        AnnonceMeuble annonce = annonceRepository.findById(annonceId)
                .filter(a -> a.getStatut() != StatutMeuble.RETIREE)
                .orElseThrow(() -> new ResourceNotFoundException("Annonce", annonceId));

        UUID autreId;
        if (annonce.getVendeurId().equals(currentUserId)) {
            if (interlocuteurId == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Precisez l'interlocuteur pour consulter cette discussion");
            }
            autreId = interlocuteurId;
        } else {
            autreId = annonce.getVendeurId();
        }

        return messageRepository.findConversation(annonceId, currentUserId, autreId).stream()
                .map(MessageMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DiscussionSummaryResponse> listerDiscussions(UUID userId) {
        List<MessageMeuble> messages = messageRepository.findAllByParticipant(userId);
        Map<String, DiscussionSummaryResponse> threads = new LinkedHashMap<>();

        for (MessageMeuble m : messages) {
            boolean sentByMe = m.getExpediteurId().equals(userId);
            UUID otherId = sentByMe ? m.getDestinataireId() : m.getExpediteurId();
            String otherName = sentByMe ? m.getDestinataireNom() : m.getExpediteurNom();
            AnnonceMeuble a = m.getAnnonce();
            String key = a.getId() + "|" + otherId;

            threads.putIfAbsent(key, new DiscussionSummaryResponse(
                    a.getId(),
                    a.getTitre(),
                    a.getPhotoUrl(),
                    a.getTypeOffre(),
                    otherId,
                    otherName,
                    m.getContenu(),
                    m.getDateEnvoi(),
                    a.getVendeurId().equals(userId)));
        }
        return new ArrayList<>(threads.values());
    }

    private String resoudreNomDestinataire(UUID annonceId, UUID vendeurId, UUID buyerId, String providedName) {
        if (providedName != null && !providedName.isBlank()) {
            return providedName.trim();
        }
        return messageRepository.findConversation(annonceId, vendeurId, buyerId).stream()
                .filter(m -> m.getExpediteurId().equals(buyerId))
                .map(MessageMeuble::getExpediteurNom)
                .findFirst()
                .orElse("Etudiant TSH");
    }

    private String resoudreNomExpediteur(String fallbackNom) {
        if (userClient == null) {
            return fallbackNom;
        }
        try {
            UserProfileDto profil = userClient.getMonProfil();
            if (profil != null && profil.nom() != null && !profil.nom().isBlank()) {
                return profil.nom().trim();
            }
        } catch (Exception e) {
            log.warn("Service User indisponible lors de l'envoi de message (repli sur JWT) : {}", e.getMessage());
        }
        return fallbackNom;
    }
}
