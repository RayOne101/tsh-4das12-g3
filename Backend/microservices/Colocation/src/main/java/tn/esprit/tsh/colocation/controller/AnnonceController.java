package tn.esprit.tsh.colocation.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.tsh.colocation.dto.AnnonceRequestDTO;
import tn.esprit.tsh.colocation.dto.AnnonceResponseDTO;
import tn.esprit.tsh.colocation.dto.StatutAnnonceRequestDTO;
import tn.esprit.tsh.colocation.service.IAnnonceService;

import java.util.List;
import java.util.UUID;

/**
 * Contrôleur REST exposant les annonces de colocation sous {@code /api/colocations/annonces}
 * (l'ancien chemin {@code /api/annonces} reste accepté).
 *
 * <p>L'identité du propriétaire est systématiquement extraite du JWT
 * ({@code jwt.getSubject()}) : le demandeur n'est jamais accepté depuis le corps
 * de la requête. Le client ne contrôle ni {@code utilisateurId}, ni {@code id},
 * ni {@code statut} (fixé à {@code ACTIVE} côté service).</p>
 */
@RestController
@RequestMapping({"/api/colocations/annonces", "/api/annonces"})
public class AnnonceController {

    private final IAnnonceService annonceService;

    public AnnonceController(IAnnonceService annonceService) {
        this.annonceService = annonceService;
    }

    /** Crée une annonce ACTIVE pour l'utilisateur connecté. */
    @PostMapping
    public ResponseEntity<AnnonceResponseDTO> creerAnnonce(
            @Valid @RequestBody AnnonceRequestDTO dto,
            @AuthenticationPrincipal Jwt jwt) {
        UUID utilisateurId = UUID.fromString(jwt.getSubject());
        AnnonceResponseDTO reponse = annonceService.creerAnnonce(dto, utilisateurId);
        return ResponseEntity.status(HttpStatus.CREATED).body(reponse);
    }

    /**
     * Retourne toutes les annonces ayant le statut ACTIVE.
     * Accessible à tout utilisateur authentifié (JWT requis).
     *
     * @return la liste des annonces actives (jamais null, éventuellement vide)
     */
    @GetMapping
    public ResponseEntity<List<AnnonceResponseDTO>> listerAnnoncesActives() {
        List<AnnonceResponseDTO> annonces = annonceService.listerAnnoncesActives();
        return ResponseEntity.ok(annonces);
    }

    /** Liste les annonces de l'utilisateur connecté, quel que soit leur statut. */
    @GetMapping("/me")
    public ResponseEntity<List<AnnonceResponseDTO>> listerMesAnnonces(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(annonceService.listerParUtilisateur(UUID.fromString(jwt.getSubject())));
    }

    /** Met en pause, réactive ou clôture une annonce (propriétaire uniquement). */
    @PatchMapping("/{id}/statut")
    public ResponseEntity<AnnonceResponseDTO> changerStatut(
            @PathVariable UUID id,
            @Valid @RequestBody StatutAnnonceRequestDTO dto,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(
                annonceService.changerStatut(id, dto.getStatut(), UUID.fromString(jwt.getSubject())));
    }

    /** Retourne une annonce par son identifiant. */
    @GetMapping("/{id}")
    public ResponseEntity<AnnonceResponseDTO> getAnnonceParId(@PathVariable UUID id) {
        return ResponseEntity.ok(annonceService.getAnnonceParId(id));
    }
}