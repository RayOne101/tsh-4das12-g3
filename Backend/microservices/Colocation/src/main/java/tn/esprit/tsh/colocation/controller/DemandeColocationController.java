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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.tsh.colocation.dto.DemandeColocationRequestDTO;
import tn.esprit.tsh.colocation.dto.DemandeColocationResponseDTO;
import tn.esprit.tsh.colocation.dto.StatutDemandeRequestDTO;
import tn.esprit.tsh.colocation.exception.ErrorResponse;
import tn.esprit.tsh.colocation.service.IDemandeColocationService;

import java.util.List;
import java.util.UUID;

/**
 * Contrôleur REST exposant les demandes de colocation sous {@code /api/colocations/demandes}
 * (l'ancien chemin {@code /api/demandes} reste accepté).
 *
 * <p>L'identité de l'utilisateur connecté est systématiquement extraite du JWT
 * ({@code jwt.getSubject()}) : le demandeur et le cible ne sont jamais acceptés
 * depuis le corps de la requête.</p>
 */
@Tag(name = "Demandes", description = "Demandes de colocation")
@ApiResponse(responseCode = "401", description = "Jeton absent, invalide ou expire", content = @Content)
@RestController
@RequestMapping({"/api/colocations/demandes", "/api/demandes"})
public class DemandeColocationController {

    private final IDemandeColocationService demandeService;

    public DemandeColocationController(IDemandeColocationService demandeService) {
        this.demandeService = demandeService;
    }

    /** Crée une demande pour l'utilisateur connecté (statut EN_ATTENTE). */
    @PostMapping
    @Operation(summary = "Envoyer une demande")
    @ApiResponse(responseCode = "201", description = "Demande creee")
    @ApiResponse(responseCode = "400", description = "Annonce inactive, demande en double ou sur sa propre annonce",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Annonce introuvable",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<DemandeColocationResponseDTO> creerDemande(
            @Valid @RequestBody DemandeColocationRequestDTO dto,
            @AuthenticationPrincipal Jwt jwt) {
        UUID demandeurId = UUID.fromString(jwt.getSubject());
        DemandeColocationResponseDTO reponse = demandeService.creerDemande(dto, demandeurId);
        return ResponseEntity.status(HttpStatus.CREATED).body(reponse);
    }

    /** Retourne une demande si l'utilisateur connecté en est le demandeur ou le cible. */
    @GetMapping("/{id}")
    @Operation(summary = "Consulter une demande")
    @ApiResponse(responseCode = "200", description = "Demande trouvee")
    @ApiResponse(responseCode = "403", description = "Action non autorisee pour cet utilisateur",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Demande introuvable",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<DemandeColocationResponseDTO> getDemandeParId(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        UUID utilisateurId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(demandeService.getDemandeParId(id, utilisateurId));
    }

    /** Liste toutes les demandes de l'utilisateur connecté, envoyées et reçues. */
    @GetMapping
    @Operation(summary = "Lister ses demandes envoyees et recues")
    @ApiResponse(responseCode = "200", description = "Liste, eventuellement vide")
    public ResponseEntity<List<DemandeColocationResponseDTO>> listerMesDemandes(
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(demandeService.listerMesDemandes(UUID.fromString(jwt.getSubject())));
    }

    /** Accepte ou refuse la demande (cible), ou l'annule (demandeur). */
    @PatchMapping("/{id}/statut")
    @Operation(summary = "Accepter, refuser ou annuler une demande")
    @ApiResponse(responseCode = "200", description = "Statut modifie")
    @ApiResponse(responseCode = "400", description = "Demande deja traitee ou statut invalide",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403", description = "Action non autorisee pour cet utilisateur",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Demande introuvable",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<DemandeColocationResponseDTO> changerStatut(
            @PathVariable UUID id,
            @Valid @RequestBody StatutDemandeRequestDTO dto,
            @AuthenticationPrincipal Jwt jwt) {
        UUID utilisateurId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(demandeService.changerStatut(id, dto.getStatut(), utilisateurId));
    }

    /** Liste les demandes envoyées par l'utilisateur connecté. */
    @GetMapping("/envoyees")
    @Operation(summary = "Lister ses demandes envoyees")
    @ApiResponse(responseCode = "200", description = "Liste, eventuellement vide")
    public ResponseEntity<List<DemandeColocationResponseDTO>> listerDemandesEnvoyees(
            @AuthenticationPrincipal Jwt jwt) {
        UUID demandeurId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(demandeService.listerDemandesEnvoyees(demandeurId));
    }

    /** Liste les demandes reçues par l'utilisateur connecté (cible). */
    @GetMapping("/recues")
    @Operation(summary = "Lister ses demandes recues")
    @ApiResponse(responseCode = "200", description = "Liste, eventuellement vide")
    public ResponseEntity<List<DemandeColocationResponseDTO>> listerDemandesRecues(
            @AuthenticationPrincipal Jwt jwt) {
        UUID cibleId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(demandeService.listerDemandesRecues(cibleId));
    }

    /** Le cible accepte la demande. */
    @PutMapping("/{id}/accepter")
    @Operation(summary = "Accepter une demande recue")
    @ApiResponse(responseCode = "200", description = "Demande acceptee")
    @ApiResponse(responseCode = "400", description = "Demande deja traitee ou statut invalide",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403", description = "Action non autorisee pour cet utilisateur",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Demande introuvable",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<DemandeColocationResponseDTO> accepterDemande(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        UUID cibleId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(demandeService.accepterDemande(id, cibleId));
    }

    /** Le cible refuse la demande. */
    @PutMapping("/{id}/refuser")
    @Operation(summary = "Refuser une demande recue")
    @ApiResponse(responseCode = "200", description = "Demande refusee")
    @ApiResponse(responseCode = "400", description = "Demande deja traitee ou statut invalide",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403", description = "Action non autorisee pour cet utilisateur",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Demande introuvable",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<DemandeColocationResponseDTO> refuserDemande(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        UUID cibleId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(demandeService.refuserDemande(id, cibleId));
    }

    /** Le demandeur annule la demande. */
    @PutMapping("/{id}/annuler")
    @Operation(summary = "Annuler sa demande")
    @ApiResponse(responseCode = "200", description = "Demande annulee")
    @ApiResponse(responseCode = "400", description = "Demande deja traitee ou statut invalide",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403", description = "Action non autorisee pour cet utilisateur",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Demande introuvable",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<DemandeColocationResponseDTO> annulerDemande(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        UUID demandeurId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(demandeService.annulerDemande(id, demandeurId));
    }
}