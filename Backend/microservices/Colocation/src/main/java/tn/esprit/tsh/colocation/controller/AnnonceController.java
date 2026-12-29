package tn.esprit.tsh.colocation.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.tsh.colocation.dto.AnnonceRequestDTO;
import tn.esprit.tsh.colocation.dto.AnnonceResponseDTO;
import tn.esprit.tsh.colocation.dto.StatutAnnonceRequestDTO;
import tn.esprit.tsh.colocation.exception.ErrorResponse;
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
@Tag(name = "Annonces", description = "Annonces de colocation")
@ApiResponse(responseCode = "401", description = "Jeton absent, invalide ou expire", content = @Content)
@RestController
@RequestMapping({"/api/colocations/annonces", "/api/annonces"})
public class AnnonceController {

    private final IAnnonceService annonceService;

    public AnnonceController(IAnnonceService annonceService) {
        this.annonceService = annonceService;
    }

    /** Crée une annonce ACTIVE pour l'utilisateur connecté. */
    @PostMapping
    @Operation(summary = "Publier une annonce")
    @ApiResponse(responseCode = "201", description = "Annonce creee")
    @ApiResponse(responseCode = "400", description = "Donnees invalides",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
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
    @Operation(summary = "Lister les annonces actives")
    @ApiResponse(responseCode = "200", description = "Liste, eventuellement vide")
    public ResponseEntity<List<AnnonceResponseDTO>> listerAnnoncesActives() {
        List<AnnonceResponseDTO> annonces = annonceService.listerAnnoncesActives();
        return ResponseEntity.ok(annonces);
    }

    /** Liste les annonces de l'utilisateur connecté, quel que soit leur statut. */
    @GetMapping("/me")
    @Operation(summary = "Lister ses propres annonces")
    @ApiResponse(responseCode = "200", description = "Annonces de l'utilisateur, tous statuts")
    public ResponseEntity<List<AnnonceResponseDTO>> listerMesAnnonces(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(annonceService.listerParUtilisateur(UUID.fromString(jwt.getSubject())));
    }

    /** Modifie une annonce (propriétaire uniquement). */
    @PutMapping("/{id}")
    @Operation(summary = "Modifier son annonce")
    @ApiResponse(responseCode = "200", description = "Annonce modifiee")
    @ApiResponse(responseCode = "400", description = "Donnees invalides ou annonce cloturee",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403", description = "Annonce d'un autre utilisateur",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Annonce introuvable",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<AnnonceResponseDTO> modifierAnnonce(
            @PathVariable UUID id,
            @Valid @RequestBody AnnonceRequestDTO dto,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(annonceService.modifierAnnonce(id, dto, UUID.fromString(jwt.getSubject())));
    }

    /** Supprime une annonce sans demande (propriétaire uniquement). */
    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer son annonce")
    @ApiResponse(responseCode = "204", description = "Annonce supprimee")
    @ApiResponse(responseCode = "403", description = "Annonce d'un autre utilisateur",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Annonce introuvable",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "Annonce ayant deja recu une demande",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<Void> supprimerAnnonce(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        annonceService.supprimerAnnonce(id, UUID.fromString(jwt.getSubject()));
        return ResponseEntity.noContent().build();
    }

    /** Met en pause, réactive ou clôture une annonce (propriétaire uniquement). */
    @PatchMapping("/{id}/statut")
    @Operation(summary = "Mettre en pause, reactiver ou cloturer son annonce")
    @ApiResponse(responseCode = "200", description = "Statut modifie")
    @ApiResponse(responseCode = "400", description = "Statut invalide ou annonce cloturee",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403", description = "Annonce d'un autre utilisateur",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Annonce introuvable",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<AnnonceResponseDTO> changerStatut(
            @PathVariable UUID id,
            @Valid @RequestBody StatutAnnonceRequestDTO dto,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(
                annonceService.changerStatut(id, dto.getStatut(), UUID.fromString(jwt.getSubject())));
    }

    /** Retourne une annonce par son identifiant. */
    @GetMapping("/{id}")
    @Operation(summary = "Consulter une annonce")
    @ApiResponse(responseCode = "200", description = "Annonce trouvee")
    @ApiResponse(responseCode = "400", description = "Identifiant mal forme",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Annonce introuvable",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<AnnonceResponseDTO> getAnnonceParId(@PathVariable UUID id) {
        return ResponseEntity.ok(annonceService.getAnnonceParId(id));
    }
}