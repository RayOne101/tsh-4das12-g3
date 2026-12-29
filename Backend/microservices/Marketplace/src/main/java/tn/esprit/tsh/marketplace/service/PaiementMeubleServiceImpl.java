package tn.esprit.tsh.marketplace.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.marketplace.client.UserClient;
import tn.esprit.tsh.marketplace.dto.PaiementRequest;
import tn.esprit.tsh.marketplace.dto.PaiementResponse;
import tn.esprit.tsh.marketplace.dto.UserProfileDto;
import tn.esprit.tsh.marketplace.entity.*;
import tn.esprit.tsh.marketplace.exception.ResourceNotFoundException;
import tn.esprit.tsh.marketplace.mapper.PaiementMapper;
import tn.esprit.tsh.marketplace.repository.AnnonceMeubleRepository;
import tn.esprit.tsh.marketplace.repository.DemandeMeubleRepository;
import tn.esprit.tsh.marketplace.repository.PaiementMeubleRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class PaiementMeubleServiceImpl implements IPaiementMeubleService {

    private static final Logger log = LoggerFactory.getLogger(PaiementMeubleServiceImpl.class);

    private final PaiementMeubleRepository paiementRepository;
    private final AnnonceMeubleRepository annonceRepository;
    private final DemandeMeubleRepository demandeRepository;
    private final UserClient userClient;
    private final MarketplaceEventProducer eventProducer;
    private final INotificationMeubleService notificationService;

    @Autowired
    public PaiementMeubleServiceImpl(PaiementMeubleRepository paiementRepository,
                                     AnnonceMeubleRepository annonceRepository,
                                     DemandeMeubleRepository demandeRepository,
                                     @Autowired(required = false) UserClient userClient,
                                     @Autowired(required = false) MarketplaceEventProducer eventProducer,
                                     @Autowired(required = false) INotificationMeubleService notificationService) {
        this.paiementRepository = paiementRepository;
        this.annonceRepository = annonceRepository;
        this.demandeRepository = demandeRepository;
        this.userClient = userClient;
        this.eventProducer = eventProducer;
        this.notificationService = notificationService;
    }

    @Override
    public PaiementResponse payer(UUID annonceId, UUID acheteurId, String acheteurNom, PaiementRequest dto) {
        AnnonceMeuble annonce = annonceRepository.findById(annonceId)
                .filter(a -> a.getStatut() != StatutMeuble.RETIREE)
                .orElseThrow(() -> new ResourceNotFoundException("Annonce", annonceId));

        if (annonce.getTypeOffre() != TypeOffre.VENTE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Le paiement concerne uniquement les annonces de type VENTE (utilisez la discussion pour un don ou echange)");
        }
        if (annonce.getStatut() != StatutMeuble.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Ce meuble n'est plus disponible (" + annonce.getStatut() + ")");
        }
        if (annonce.getVendeurId().equals(acheteurId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vous ne pouvez pas acheter votre propre annonce");
        }

        String nomOfficiel = resoudreNomAcheteur(acheteurNom);
        String reference = "TSH-MKT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String adresseLivraison = dto.adresseLivraison() != null && !dto.adresseLivraison().isBlank()
                ? dto.adresseLivraison().trim()
                : annonce.getVille();

        PaiementMeuble paiement = PaiementMeuble.builder()
                .annonce(annonce)
                .acheteurId(acheteurId)
                .acheteurNom(nomOfficiel)
                .montant(annonce.getPrix())
                .methode(dto.methode())
                .referenceTransaction(reference)
                .carteMasquee(null)
                .adresseLivraison(adresseLivraison)
                .statut(StatutPaiement.ECHOU)
                .datePaiement(LocalDateTime.now())
                .build();

        if (dto.methode() == MethodePaiement.CARTE_BANCAIRE) {
            if (carteRefusee(dto)) {
                paiement.setCarteMasquee(masquerNumero(dto.numeroCarte()));
                return PaiementMapper.toResponse(paiementRepository.save(paiement));
            }
            paiement.setCarteMasquee(validerEtMasquerCarte(dto));
        }

        paiement.setStatut(dto.methode() == MethodePaiement.PAIEMENT_A_LA_LIVRAISON
                ? StatutPaiement.EN_ATTENTE_LIVRAISON
                : StatutPaiement.PAYE);

        StatutMeuble nouveauStatutAnnonce = dto.methode() == MethodePaiement.PAIEMENT_A_LA_LIVRAISON
                ? StatutMeuble.RESERVEE
                : StatutMeuble.VENDUE;

        annonce.setStatut(nouveauStatutAnnonce);
        annonceRepository.save(annonce);

        List<DemandeMeuble> enAttente = demandeRepository.findByAnnonceIdAndStatutAndIdNot(
                annonce.getId(), StatutDemande.EN_ATTENTE, UUID.randomUUID());
        if (!enAttente.isEmpty()) {
            enAttente.forEach(d -> d.setStatut(StatutDemande.REFUSEE));
            demandeRepository.saveAll(enAttente);
        }

        PaiementMeuble saved = paiementRepository.save(paiement);
        if (notificationService != null) {
            boolean payeDirect = saved.getStatut() == StatutPaiement.PAYE;
            notificationService.notifier(
                    annonce.getVendeurId(),
                    acheteurId,
                    nomOfficiel,
                    annonce.getId(),
                    annonce.getTitre(),
                    TypeNotificationMeuble.PAIEMENT_RECU,
                    payeDirect ? "Paiement reçu !" : "Réservation à la livraison",
                    payeDirect
                            ? nomOfficiel + " a payé " + annonce.getPrix() + " DT pour « " + annonce.getTitre() + " » (réf. " + reference + ")"
                            : nomOfficiel + " a réservé « " + annonce.getTitre() + " » à la livraison (réf. " + reference + ")",
                    false);
            notificationService.notifier(
                    acheteurId,
                    acheteurId,
                    annonce.getVendeurNom(),
                    annonce.getId(),
                    annonce.getTitre(),
                    TypeNotificationMeuble.PAIEMENT_EFFECTUE,
                    payeDirect ? "Paiement effectué" : "Commande enregistrée",
                    payeDirect
                            ? "Votre paiement de " + annonce.getPrix() + " DT pour « " + annonce.getTitre() + " » est confirmé (réf. " + reference + ")"
                            : "Votre commande à la livraison pour « " + annonce.getTitre() + " » est enregistrée (réf. " + reference + ")",
                    true);
        }
        if (eventProducer != null) {
            eventProducer.publierEvenement(
                    "PAIEMENT_EFFECTUE",
                    String.valueOf(annonce.getId()),
                    reference + "|" + annonce.getPrix() + "|" + dto.methode());
        }
        return PaiementMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaiementResponse> listerAchats(UUID acheteurId) {
        return paiementRepository.findByAcheteurIdOrderByDatePaiementDesc(acheteurId).stream()
                .map(PaiementMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaiementResponse> listerVentes(UUID vendeurId) {
        return paiementRepository.findByAnnonceVendeurIdOrderByDatePaiementDesc(vendeurId).stream()
                .map(PaiementMapper::toResponse)
                .toList();
    }

    private static String validerEtMasquerCarte(PaiementRequest dto) {
        if (dto.titulaireCarte() == null || dto.titulaireCarte().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nom du titulaire de carte obligatoire");
        }
        String digits = dto.numeroCarte() == null ? "" : dto.numeroCarte().replaceAll("\\D", "");
        if (digits.length() < 12 || digits.length() > 19) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Numero de carte invalide (12 a 19 chiffres)");
        }
        if (dto.expirationCarte() == null || !dto.expirationCarte().trim().matches("^(0[1-9]|1[0-2])/\\d{2}$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Date d'expiration invalide (MM/AA)");
        }
        if (dto.cvv() == null || !dto.cvv().trim().matches("^\\d{3,4}$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Code CVV invalide (3 ou 4 chiffres)");
        }
        return "**** **** **** " + digits.substring(digits.length() - 4);
    }

    private static String masquerNumero(String numeroCarte) {
        String digits = numeroCarte == null ? "" : numeroCarte.replaceAll("\\D", "");
        if (digits.length() < 4) {
            return null;
        }
        return "**** **** **** " + digits.substring(digits.length() - 4);
    }

    private static boolean carteRefusee(PaiementRequest dto) {
        if (dto.titulaireCarte() == null || dto.titulaireCarte().isBlank()) {
            return false;
        }
        String digits = dto.numeroCarte() == null ? "" : dto.numeroCarte().replaceAll("\\D", "");
        if (digits.length() < 12 || digits.length() > 19) {
            return false;
        }
        if (dto.expirationCarte() == null || !dto.expirationCarte().trim().matches("^(0[1-9]|1[0-2])/\\d{2}$")) {
            return false;
        }
        if (dto.cvv() == null || !dto.cvv().trim().matches("^\\d{3,4}$")) {
            return false;
        }
        return expirationPassee(dto.expirationCarte()) || !luhnValide(digits);
    }

    private static boolean expirationPassee(String expiration) {
        String[] parts = expiration.trim().split("/");
        int mois = Integer.parseInt(parts[0]);
        int annee = 2000 + Integer.parseInt(parts[1]);
        LocalDate fin = LocalDate.of(annee, mois, 1).plusMonths(1).minusDays(1);
        return LocalDate.now().isAfter(fin);
    }

    private static boolean luhnValide(String numero) {
        int somme = 0;
        boolean doublePosition = false;
        for (int i = numero.length() - 1; i >= 0; i--) {
            int chiffre = numero.charAt(i) - '0';
            if (doublePosition) {
                chiffre *= 2;
                if (chiffre > 9) {
                    chiffre -= 9;
                }
            }
            somme += chiffre;
            doublePosition = !doublePosition;
        }
        return somme % 10 == 0;
    }

    private String resoudreNomAcheteur(String fallbackNom) {
        if (userClient == null) {
            return fallbackNom;
        }
        try {
            UserProfileDto profil = userClient.getMonProfil();
            if (profil != null && profil.nom() != null && !profil.nom().isBlank()) {
                return profil.nom().trim();
            }
        } catch (Exception e) {
            log.warn("Service User indisponible lors du paiement (repli sur JWT) : {}", e.getMessage());
        }
        return fallbackNom;
    }
}
