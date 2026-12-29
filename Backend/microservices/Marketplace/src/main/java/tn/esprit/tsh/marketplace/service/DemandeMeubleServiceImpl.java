package tn.esprit.tsh.marketplace.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.marketplace.client.UserClient;
import tn.esprit.tsh.marketplace.dto.DemandeRequest;
import tn.esprit.tsh.marketplace.dto.DemandeResponse;
import tn.esprit.tsh.marketplace.dto.UserProfileDto;
import tn.esprit.tsh.marketplace.entity.AnnonceMeuble;
import tn.esprit.tsh.marketplace.entity.DemandeMeuble;
import tn.esprit.tsh.marketplace.entity.StatutDemande;
import tn.esprit.tsh.marketplace.entity.StatutMeuble;
import tn.esprit.tsh.marketplace.entity.TypeNotificationMeuble;
import tn.esprit.tsh.marketplace.exception.ForbiddenException;
import tn.esprit.tsh.marketplace.exception.ResourceNotFoundException;
import tn.esprit.tsh.marketplace.mapper.DemandeMapper;
import tn.esprit.tsh.marketplace.repository.AnnonceMeubleRepository;
import tn.esprit.tsh.marketplace.repository.DemandeMeubleRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class DemandeMeubleServiceImpl implements IDemandeMeubleService {

    private static final Logger log = LoggerFactory.getLogger(DemandeMeubleServiceImpl.class);

    private final DemandeMeubleRepository demandeRepository;
    private final AnnonceMeubleRepository annonceRepository;
    private final UserClient userClient;
    private final MarketplaceEventProducer eventProducer;
    private final INotificationMeubleService notificationService;

    @Autowired
    public DemandeMeubleServiceImpl(DemandeMeubleRepository demandeRepository,
                                    AnnonceMeubleRepository annonceRepository,
                                    @Autowired(required = false) UserClient userClient,
                                    @Autowired(required = false) MarketplaceEventProducer eventProducer,
                                    @Autowired(required = false) INotificationMeubleService notificationService) {
        this.demandeRepository = demandeRepository;
        this.annonceRepository = annonceRepository;
        this.userClient = userClient;
        this.eventProducer = eventProducer;
        this.notificationService = notificationService;
    }

    @Override
    public DemandeResponse creer(UUID annonceId, UUID demandeurId, String demandeurNom, DemandeRequest dto) {
        AnnonceMeuble annonce = annonceRepository.findById(annonceId)
                .filter(a -> a.getStatut() != StatutMeuble.RETIREE)
                .orElseThrow(() -> new ResourceNotFoundException("Annonce", annonceId));

        if (annonce.getStatut() != StatutMeuble.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cette annonce n'est plus disponible (" + annonce.getStatut() + ")");
        }
        if (annonce.getVendeurId().equals(demandeurId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vous ne pouvez pas envoyer une demande sur votre propre annonce");
        }
        if (demandeRepository.existsByAnnonceIdAndDemandeurIdAndStatut(
                annonceId, demandeurId, StatutDemande.EN_ATTENTE)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vous avez deja une demande en attente sur cette annonce");
        }

        String nomOfficiel = resoudreNomDemandeur(demandeurNom);
        DemandeMeuble demande = DemandeMeuble.builder()
                .annonce(annonce)
                .demandeurId(demandeurId)
                .demandeurNom(nomOfficiel)
                .prixPropose(dto.prixPropose())
                .message(dto.message().trim())
                .statut(StatutDemande.EN_ATTENTE)
                .dateCreation(LocalDateTime.now())
                .build();

        DemandeMeuble saved = demandeRepository.save(demande);
        if (notificationService != null) {
            notificationService.notifier(
                    annonce.getVendeurId(),
                    demandeurId,
                    nomOfficiel,
                    annonce.getId(),
                    annonce.getTitre(),
                    TypeNotificationMeuble.DEMANDE_RECUE,
                    "Nouvelle demande reçue",
                    nomOfficiel + " souhaite « " + annonce.getTitre() + " » : " + saved.getMessage(),
                    false);
            notificationService.notifier(
                    demandeurId,
                    demandeurId,
                    annonce.getVendeurNom(),
                    annonce.getId(),
                    annonce.getTitre(),
                    TypeNotificationMeuble.DEMANDE_ENVOYEE,
                    "Demande envoyée",
                    "Votre demande pour « " + annonce.getTitre() + " » a été envoyée à " + annonce.getVendeurNom(),
                    true);
        }
        publier("DEMANDE_CREEE", saved);
        return DemandeMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DemandeResponse> listerParAnnonce(UUID annonceId, UUID userId) {
        AnnonceMeuble annonce = annonceRepository.findById(annonceId)
                .filter(a -> a.getStatut() != StatutMeuble.RETIREE)
                .orElseThrow(() -> new ResourceNotFoundException("Annonce", annonceId));
        if (!annonce.getVendeurId().equals(userId)) {
            throw new ForbiddenException("Seul le vendeur peut consulter les demandes de cette annonce");
        }
        return demandeRepository.findByAnnonceIdOrderByDateCreationDesc(annonceId).stream()
                .map(DemandeMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DemandeResponse> listerEnvoyees(UUID demandeurId) {
        return demandeRepository.findByDemandeurIdOrderByDateCreationDesc(demandeurId).stream()
                .map(DemandeMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DemandeResponse> listerRecues(UUID vendeurId) {
        return demandeRepository.findByAnnonceVendeurIdOrderByDateCreationDesc(vendeurId).stream()
                .map(DemandeMapper::toResponse)
                .toList();
    }

    @Override
    public DemandeResponse accepter(UUID demandeId, UUID vendeurId) {
        DemandeMeuble demande = trouverDemande(demandeId);
        AnnonceMeuble annonce = demande.getAnnonce();
        if (!annonce.getVendeurId().equals(vendeurId)) {
            throw new ForbiddenException("Seul le vendeur peut accepter cette demande");
        }
        if (demande.getStatut() != StatutDemande.EN_ATTENTE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cette demande a deja ete traitee (" + demande.getStatut() + ")");
        }
        if (annonce.getStatut() != StatutMeuble.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "L'annonce n'est plus active (" + annonce.getStatut() + ")");
        }

        demande.setStatut(StatutDemande.ACCEPTEE);
        annonce.setStatut(StatutMeuble.RESERVEE);
        annonceRepository.save(annonce);

        // Refuse automatiquement les autres demandes en attente sur la meme annonce.
        List<DemandeMeuble> autres = demandeRepository.findByAnnonceIdAndStatutAndIdNot(
                annonce.getId(), StatutDemande.EN_ATTENTE, demandeId);
        for (DemandeMeuble autre : autres) {
            autre.setStatut(StatutDemande.REFUSEE);
        }
        if (!autres.isEmpty()) {
            demandeRepository.saveAll(autres);
        }

        DemandeMeuble saved = demandeRepository.save(demande);
        if (notificationService != null) {
            notificationService.notifier(
                    saved.getDemandeurId(),
                    vendeurId,
                    annonce.getVendeurNom(),
                    annonce.getId(),
                    annonce.getTitre(),
                    TypeNotificationMeuble.DEMANDE_ACCEPTEE,
                    "Demande acceptée !",
                    annonce.getVendeurNom() + " a accepté votre demande pour « " + annonce.getTitre() + " »",
                    false);
            notificationService.notifier(
                    vendeurId,
                    vendeurId,
                    saved.getDemandeurNom(),
                    annonce.getId(),
                    annonce.getTitre(),
                    TypeNotificationMeuble.DEMANDE_ACCEPTEE,
                    "Demande acceptée",
                    "Vous avez accepté la demande de " + saved.getDemandeurNom() + " pour « " + annonce.getTitre() + " »",
                    true);
            for (DemandeMeuble autre : autres) {
                notificationService.notifier(
                        autre.getDemandeurId(),
                        vendeurId,
                        annonce.getVendeurNom(),
                        annonce.getId(),
                        annonce.getTitre(),
                        TypeNotificationMeuble.DEMANDE_REFUSEE,
                        "Demande clôturée",
                        "L'annonce « " + annonce.getTitre() + " » a été réservée pour une autre demande",
                        false);
            }
        }
        publier("DEMANDE_ACCEPTEE", saved);
        return DemandeMapper.toResponse(saved);
    }

    @Override
    public DemandeResponse refuser(UUID demandeId, UUID vendeurId) {
        DemandeMeuble demande = trouverDemande(demandeId);
        if (!demande.getAnnonce().getVendeurId().equals(vendeurId)) {
            throw new ForbiddenException("Seul le vendeur peut refuser cette demande");
        }
        if (demande.getStatut() != StatutDemande.EN_ATTENTE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cette demande a deja ete traitee (" + demande.getStatut() + ")");
        }
        demande.setStatut(StatutDemande.REFUSEE);
        DemandeMeuble saved = demandeRepository.save(demande);
        if (notificationService != null) {
            AnnonceMeuble annonce = saved.getAnnonce();
            notificationService.notifier(
                    saved.getDemandeurId(),
                    vendeurId,
                    annonce.getVendeurNom(),
                    annonce.getId(),
                    annonce.getTitre(),
                    TypeNotificationMeuble.DEMANDE_REFUSEE,
                    "Demande refusée",
                    annonce.getVendeurNom() + " a refusé votre demande pour « " + annonce.getTitre() + " »",
                    false);
        }
        publier("DEMANDE_REFUSEE", saved);
        return DemandeMapper.toResponse(saved);
    }

    @Override
    public DemandeResponse annuler(UUID demandeId, UUID demandeurId) {
        DemandeMeuble demande = trouverDemande(demandeId);
        if (!demande.getDemandeurId().equals(demandeurId)) {
            throw new ForbiddenException("Seul le demandeur peut annuler sa demande");
        }
        if (demande.getStatut() != StatutDemande.EN_ATTENTE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Seule une demande en attente peut etre annulee");
        }
        demande.setStatut(StatutDemande.ANNULEE);
        DemandeMeuble saved = demandeRepository.save(demande);
        if (notificationService != null) {
            AnnonceMeuble annonce = saved.getAnnonce();
            notificationService.notifier(
                    annonce.getVendeurId(),
                    demandeurId,
                    saved.getDemandeurNom(),
                    annonce.getId(),
                    annonce.getTitre(),
                    TypeNotificationMeuble.DEMANDE_ANNULEE,
                    "Demande annulée",
                    saved.getDemandeurNom() + " a annulé sa demande pour « " + annonce.getTitre() + " »",
                    false);
        }
        publier("DEMANDE_ANNULEE", saved);
        return DemandeMapper.toResponse(saved);
    }

    private DemandeMeuble trouverDemande(UUID demandeId) {
        return demandeRepository.findById(demandeId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande", demandeId));
    }

    private String resoudreNomDemandeur(String fallbackNom) {
        if (userClient == null) {
            return fallbackNom;
        }
        try {
            UserProfileDto profil = userClient.getMonProfil();
            if (profil != null && profil.nom() != null && !profil.nom().isBlank()) {
                return profil.nom().trim();
            }
        } catch (Exception e) {
            log.warn("Service User indisponible lors de la demande (repli sur JWT) : {}", e.getMessage());
        }
        return fallbackNom;
    }

    private void publier(String typeEvenement, DemandeMeuble demande) {
        if (eventProducer == null) {
            return;
        }
        eventProducer.publierEvenement(
                typeEvenement,
                String.valueOf(demande.getAnnonce().getId()),
                demande.getId() + "|" + demande.getDemandeurNom() + "|" + demande.getStatut());
    }
}
