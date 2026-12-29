package tn.esprit.tsh.colocation.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.tsh.colocation.dto.SuggestionResponseDTO;
import tn.esprit.tsh.colocation.entity.Annonce;
import tn.esprit.tsh.colocation.entity.CritereMatching;
import tn.esprit.tsh.colocation.entity.DemandeColocation;
import tn.esprit.tsh.colocation.entity.ProfilColocation;
import tn.esprit.tsh.colocation.entity.StatutAnnonce;
import tn.esprit.tsh.colocation.entity.StatutDemande;
import tn.esprit.tsh.colocation.entity.Suggestion;
import tn.esprit.tsh.colocation.entity.TypeAnnonce;
import tn.esprit.tsh.colocation.exception.ResourceNotFoundException;
import tn.esprit.tsh.colocation.mapper.AnnonceMapper;
import tn.esprit.tsh.colocation.repository.AnnonceRepository;
import tn.esprit.tsh.colocation.repository.DemandeColocationRepository;
import tn.esprit.tsh.colocation.repository.ProfilColocationRepository;
import tn.esprit.tsh.colocation.repository.SuggestionRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class SuggestionServiceImpl implements ISuggestionService {

    private final SuggestionRepository suggestionRepository;
    private final ProfilColocationRepository profilRepository;
    private final AnnonceRepository annonceRepository;
    private final DemandeColocationRepository demandeRepository;
    private final CalculateurCompatibilite calculateur;
    private final int scoreMinimum;

    public SuggestionServiceImpl(SuggestionRepository suggestionRepository,
                                 ProfilColocationRepository profilRepository,
                                 AnnonceRepository annonceRepository,
                                 DemandeColocationRepository demandeRepository,
                                 CalculateurCompatibilite calculateur,
                                 @Value("${tsh.matching.score-minimum:40}") int scoreMinimum) {
        this.suggestionRepository = suggestionRepository;
        this.profilRepository = profilRepository;
        this.annonceRepository = annonceRepository;
        this.demandeRepository = demandeRepository;
        this.calculateur = calculateur;
        this.scoreMinimum = scoreMinimum;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SuggestionResponseDTO> listerSuggestions(UUID utilisateurId) {
        if (!profilRepository.existsById(utilisateurId)) {
            throw new ResourceNotFoundException(
                    "Completez votre profil de colocation pour obtenir des suggestions");
        }
        List<Suggestion> suggestions = suggestionRepository.findByUtilisateurIdOrderByScoreDesc(utilisateurId);
        Map<UUID, Annonce> annonces = annonceRepository
                .findAllById(suggestions.stream().map(Suggestion::getAnnonceId).toList()).stream()
                .collect(Collectors.toMap(Annonce::getId, Function.identity()));
        return suggestions.stream()
                // L'annonce a pu être suspendue ou clôturée depuis le dernier calcul.
                .filter(s -> annonces.containsKey(s.getAnnonceId())
                        && annonces.get(s.getAnnonceId()).getStatut() == StatutAnnonce.ACTIVE)
                .map(s -> new SuggestionResponseDTO(
                        AnnonceMapper.toResponseDTO(annonces.get(s.getAnnonceId())),
                        s.getScore(),
                        s.getCriteres().isEmpty() ? List.of() : List.of(s.getCriteres().split(",")),
                        s.getDateCalcul()))
                .toList();
    }

    @Override
    @Transactional
    public void actualiserPour(UUID utilisateurId) {
        profilRepository.findById(utilisateurId).ifPresent(profil -> actualiser(List.of(profil)));
    }

    @Override
    @Transactional
    public void actualiserTous() {
        actualiser(profilRepository.findAll());
    }

    private void actualiser(List<ProfilColocation> aActualiser) {
        List<Annonce> annonces = annonceRepository.findByStatut(StatutAnnonce.ACTIVE);
        Map<UUID, ProfilColocation> annonceurs = profilRepository
                .findAllById(annonces.stream().map(Annonce::getUtilisateurId).distinct().toList()).stream()
                .collect(Collectors.toMap(ProfilColocation::getUtilisateurId, Function.identity()));
        for (ProfilColocation profil : aActualiser) {
            // Supprimer puis recréer rend l'opération idempotente : un événement reçu deux fois est sans effet.
            suggestionRepository.supprimerPourUtilisateur(profil.getUtilisateurId());
            suggestionRepository.saveAll(calculerSuggestions(profil, annonces, annonceurs));
        }
    }

    private List<Suggestion> calculerSuggestions(ProfilColocation profil, List<Annonce> annonces,
                                                 Map<UUID, ProfilColocation> annonceurs) {
        UUID utilisateurId = profil.getUtilisateurId();
        List<Annonce> sesLogements = annonces.stream()
                .filter(a -> a.getUtilisateurId().equals(utilisateurId))
                .filter(a -> a.getTypeAnnonce() == TypeAnnonce.PROPOSE_LOGEMENT)
                .toList();
        // Une demande annulée par l'utilisateur n'empêche pas de lui suggérer à nouveau l'annonce.
        Set<UUID> dejaDemandees = demandeRepository.findByDemandeurId(utilisateurId).stream()
                .filter(d -> d.getStatut() != StatutDemande.ANNULEE)
                .map(DemandeColocation::getAnnonceId)
                .collect(Collectors.toSet());

        List<Suggestion> resultat = new ArrayList<>();
        for (Annonce annonce : annonces) {
            boolean sienne = annonce.getUtilisateurId().equals(utilisateurId);
            // Deux personnes qui proposent chacune un logement n'ont rien à se suggérer.
            boolean deuxLogements = !sesLogements.isEmpty()
                    && annonce.getTypeAnnonce() == TypeAnnonce.PROPOSE_LOGEMENT;
            if (sienne || deuxLogements || dejaDemandees.contains(annonce.getId())) {
                continue;
            }
            Map<CritereMatching, Integer> points = calculateur.calculer(
                    profil, sesLogements, annonce, annonceurs.get(annonce.getUtilisateurId()));
            int score = points.values().stream().mapToInt(Integer::intValue).sum();
            if (score >= scoreMinimum) {
                resultat.add(creerSuggestion(utilisateurId, annonce, score, points));
            }
        }
        return resultat;
    }

    private Suggestion creerSuggestion(UUID utilisateurId, Annonce annonce, int score,
                                       Map<CritereMatching, Integer> points) {
        Suggestion suggestion = new Suggestion();
        suggestion.setUtilisateurId(utilisateurId);
        suggestion.setAnnonceId(annonce.getId());
        suggestion.setScore(score);
        // Un critère est annoncé comme compatible à partir de la moitié de ses points.
        suggestion.setCriteres(points.entrySet().stream()
                .filter(e -> e.getValue() * 2 >= e.getKey().getPoids())
                .map(e -> e.getKey().name())
                .collect(Collectors.joining(",")));
        suggestion.setDateCalcul(Instant.now());
        return suggestion;
    }
}
