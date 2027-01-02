package tn.esprit.tsh.marketplace.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.marketplace.client.UserClient;
import tn.esprit.tsh.marketplace.dto.AnnonceRequest;
import tn.esprit.tsh.marketplace.dto.AnnonceResponse;
import tn.esprit.tsh.marketplace.dto.UserProfileDto;
import tn.esprit.tsh.marketplace.entity.AnnonceMeuble;
import tn.esprit.tsh.marketplace.entity.CategorieMeuble;
import tn.esprit.tsh.marketplace.entity.EtatMeuble;
import tn.esprit.tsh.marketplace.entity.StatutMeuble;
import tn.esprit.tsh.marketplace.entity.TypeOffre;
import tn.esprit.tsh.marketplace.exception.ForbiddenException;
import tn.esprit.tsh.marketplace.exception.ResourceNotFoundException;
import tn.esprit.tsh.marketplace.mapper.AnnonceMapper;
import tn.esprit.tsh.marketplace.repository.AnnonceMeubleRepository;
import tn.esprit.tsh.marketplace.repository.AnnonceSpecification;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class AnnonceMeubleServiceImpl implements IAnnonceMeubleService {

    private static final Logger log = LoggerFactory.getLogger(AnnonceMeubleServiceImpl.class);

    private final AnnonceMeubleRepository repository;
    private final MediaStorageService mediaStorageService;
    private final UserClient userClient;
    private final MarketplaceEventProducer eventProducer;

    @Autowired
    public AnnonceMeubleServiceImpl(AnnonceMeubleRepository repository,
                                    MediaStorageService mediaStorageService,
                                    @Autowired(required = false) UserClient userClient,
                                    @Autowired(required = false) MarketplaceEventProducer eventProducer) {
        this.repository = repository;
        this.mediaStorageService = mediaStorageService;
        this.userClient = userClient;
        this.eventProducer = eventProducer;
    }

    @Override
    public AnnonceResponse creer(UUID vendeurId, String vendeurNom, AnnonceRequest dto) {
        String safeNom = (vendeurNom == null || vendeurNom.isBlank()) ? "Etudiant TSH" : vendeurNom.trim();
        AnnonceMeuble annonce = AnnonceMeuble.builder()
                .vendeurId(vendeurId)
                .vendeurNom(safeNom)
                .vendeurVerifie(false)
                .statut(StatutMeuble.ACTIVE)
                .datePublication(LocalDateTime.now())
                .build();
        enrichirDepuisUser(annonce);
        appliquer(annonce, dto);
        AnnonceMeuble saved = repository.save(annonce);
        publier("ANNONCE_CREEE", saved);
        return AnnonceMapper.toResponse(saved);
    }

    @Override
    public AnnonceResponse creerAvecPhoto(UUID vendeurId, String vendeurNom, AnnonceRequest dto, MultipartFile fichier) {
        mediaStorageService.validatePhoto(fichier);
        String safeNom = (vendeurNom == null || vendeurNom.isBlank()) ? "Etudiant TSH" : vendeurNom.trim();
        AnnonceMeuble annonce = AnnonceMeuble.builder()
                .vendeurId(vendeurId)
                .vendeurNom(safeNom)
                .vendeurVerifie(false)
                .statut(StatutMeuble.ACTIVE)
                .datePublication(LocalDateTime.now())
                .build();
        enrichirDepuisUser(annonce);
        appliquer(annonce, dto);
        AnnonceMeuble saved = repository.save(annonce);
        try {
            String photoUrl = mediaStorageService.uploadPhoto(saved.getId(), fichier);
            saved.setPhotoUrl(photoUrl);
            AnnonceMeuble updated = repository.save(saved);
            publier("ANNONCE_CREEE", updated);
            return AnnonceMapper.toResponse(updated);
        } catch (ResponseStatusException e) {
            // La transaction est annulee: aucune annonce orpheline ne sera conservee.
            throw e;
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Echec de l'envoi de la photo vers le stockage : annonce non publiee. Reessayez.", e);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<AnnonceResponse> lister() {
        return repository.findByStatutOrderByDatePublicationDesc(StatutMeuble.ACTIVE).stream()
                .map(AnnonceMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AnnonceResponse> listerFiltrees(String q, CategorieMeuble categorie, TypeOffre typeOffre,
                                                EtatMeuble etat, String ville, BigDecimal prixMax) {
        return repository.findAll(
                        AnnonceSpecification.activesAvecFiltres(q, categorie, typeOffre, etat, ville, prixMax),
                        Sort.by(Sort.Direction.DESC, "datePublication"))
                .stream()
                .map(AnnonceMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AnnonceResponse> rechercher(String q, CategorieMeuble categorie, TypeOffre typeOffre,
                                            EtatMeuble etat, String ville, BigDecimal prixMax, Pageable pageable) {
        return repository.findAll(
                        AnnonceSpecification.activesAvecFiltres(q, categorie, typeOffre, etat, ville, prixMax),
                        pageable)
                .map(AnnonceMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AnnonceResponse> listerMesAnnonces(UUID vendeurId) {
        return repository.findByVendeurIdAndStatutNotOrderByDatePublicationDesc(vendeurId, StatutMeuble.RETIREE).stream()
                .map(AnnonceMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AnnonceResponse trouver(UUID id) {
        return AnnonceMapper.toResponse(chercherNonRetiree(id));
    }

    @Override
    public AnnonceResponse modifier(UUID id, UUID userId, AnnonceRequest dto) {
        AnnonceMeuble annonce = chercherNonRetiree(id);
        if (!annonce.getVendeurId().equals(userId)) {
            throw new ForbiddenException("Vous ne pouvez modifier que vos propres annonces");
        }
        appliquer(annonce, dto);
        AnnonceMeuble saved = repository.save(annonce);
        publier("ANNONCE_MODIFIEE", saved);
        return AnnonceMapper.toResponse(saved);
    }

    @Override
    public AnnonceResponse changerStatut(UUID id, UUID userId, StatutMeuble statut) {
        if (statut == StatutMeuble.RETIREE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Utilisez DELETE pour retirer une annonce");
        }
        AnnonceMeuble annonce = chercherNonRetiree(id);
        if (!annonce.getVendeurId().equals(userId)) {
            throw new ForbiddenException("Vous ne pouvez modifier que vos propres annonces");
        }
        annonce.setStatut(statut);
        AnnonceMeuble saved = repository.save(annonce);
        publier("ANNONCE_STATUT_" + statut.name(), saved);
        return AnnonceMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public void verifierProprietaire(UUID id, UUID userId) {
        AnnonceMeuble annonce = chercherNonRetiree(id);
        if (!annonce.getVendeurId().equals(userId)) {
            throw new ForbiddenException("Vous ne pouvez modifier que vos propres annonces");
        }
    }

    @Override
    public AnnonceResponse mettreAJourPhoto(UUID id, UUID userId, String photoUrl) {
        AnnonceMeuble annonce = chercherNonRetiree(id);
        if (!annonce.getVendeurId().equals(userId)) {
            throw new ForbiddenException("Vous ne pouvez modifier que vos propres annonces");
        }
        annonce.setPhotoUrl(photoUrl);
        AnnonceMeuble saved = repository.save(annonce);
        publier("ANNONCE_PHOTO_AJOUTEE", saved);
        return AnnonceMapper.toResponse(saved);
    }

    /** Suppression logique : l'annonce passe a RETIREE (les demandes liees restent coherentes). */
    @Override
    public void retirer(UUID id, UUID userId, boolean admin) {
        AnnonceMeuble annonce = chercherNonRetiree(id);
        if (!admin && !annonce.getVendeurId().equals(userId)) {
            throw new ForbiddenException("Vous ne pouvez retirer que vos propres annonces");
        }
        annonce.setStatut(StatutMeuble.RETIREE);
        AnnonceMeuble saved = repository.save(annonce);
        publier("ANNONCE_RETIREE", saved);
    }

    /**
     * Communication synchrone (OpenFeign -> Eureka -> microservice User) :
     * recupere le nom officiel et le statut de verification du vendeur.
     * Repli gracieux sur les claims du JWT si le service User est arrete.
     */
    private void enrichirDepuisUser(AnnonceMeuble annonce) {
        if (userClient == null) {
            return;
        }
        try {
            UserProfileDto profil = userClient.getMonProfil();
            if (profil != null) {
                if (profil.nom() != null && !profil.nom().isBlank()) {
                    annonce.setVendeurNom(profil.nom().trim());
                }
                annonce.setVendeurVerifie(Boolean.TRUE.equals(profil.verifie()));
                log.info("Profil vendeur synchronise depuis User (verifie={})", annonce.getVendeurVerifie());
            }
        } catch (Exception e) {
            log.warn("Service User indisponible lors de la creation (repli sur JWT) : {}", e.getMessage());
        }
    }

    private void publier(String typeEvenement, AnnonceMeuble annonce) {
        if (eventProducer == null) {
            return;
        }
        eventProducer.publierEvenement(
                typeEvenement,
                String.valueOf(annonce.getId()),
                annonce.getTitre() + "|" + annonce.getCategorie() + "|" + annonce.getVille());
    }

    private AnnonceMeuble chercherNonRetiree(UUID id) {
        return repository.findById(id)
                .filter(a -> a.getStatut() != StatutMeuble.RETIREE)
                .orElseThrow(() -> new ResourceNotFoundException("Annonce", id));
    }

    private void appliquer(AnnonceMeuble annonce, AnnonceRequest dto) {
        annonce.setTitre(dto.titre().trim());
        annonce.setDescription(dto.description());
        annonce.setCategorie(dto.categorie());
        annonce.setTypeOffre(dto.typeOffre());
        annonce.setEtat(dto.etat());
        annonce.setVille(dto.ville().trim());
        if (dto.typeOffre() == TypeOffre.ECHANGE) {
            if (dto.echangeContre() == null || dto.echangeContre().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Precisez l'objet souhaite en echange");
            }
            annonce.setEchangeContre(dto.echangeContre().trim());
        } else {
            annonce.setEchangeContre(null);
        }
        // Un don est gratuit par definition ; un echange peut ne pas mentionner de prix.
        if (dto.typeOffre() == TypeOffre.DON) {
            annonce.setPrix(BigDecimal.ZERO);
        } else if (dto.typeOffre() == TypeOffre.ECHANGE) {
            annonce.setPrix(dto.prix() != null ? dto.prix() : BigDecimal.ZERO);
        } else {
            if (dto.prix() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le prix est obligatoire pour une vente");
            }
            annonce.setPrix(dto.prix());
        }
    }
}
