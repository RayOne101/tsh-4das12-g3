package tn.esprit.tsh.marketplace.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tn.esprit.tsh.marketplace.dto.DemandeRequest;
import tn.esprit.tsh.marketplace.dto.DemandeResponse;
import tn.esprit.tsh.marketplace.service.IDemandeMeubleService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/meubles")
@Tag(name = "Demandes meubles", description = "Offres d'achat, de reservation ou d'echange sur les annonces")
@ApiResponse(responseCode = "401", description = "Jeton JWT manquant ou invalide")
public class DemandeMeubleController {

    private final IDemandeMeubleService service;

    public DemandeMeubleController(IDemandeMeubleService service) {
        this.service = service;
    }

    @PostMapping("/annonces/{annonceId}/demandes")
    @Operation(summary = "Envoyer une demande ou offre sur une annonce")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Demande envoyee"),
            @ApiResponse(responseCode = "400", description = "Annonce indisponible, auto-demande ou doublon en attente"),
            @ApiResponse(responseCode = "404", description = "Annonce introuvable")
    })
    public ResponseEntity<DemandeResponse> creer(@AuthenticationPrincipal Jwt jwt,
                                                 @PathVariable UUID annonceId,
                                                 @Valid @RequestBody DemandeRequest dto) {
        DemandeResponse cree = service.creer(
                annonceId, JwtUtils.userId(jwt), JwtUtils.nomUtilisateur(jwt), dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(cree);
    }

    @GetMapping("/annonces/{annonceId}/demandes")
    @Operation(summary = "Lister les demandes recues sur une annonce (vendeur uniquement)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste des demandes"),
            @ApiResponse(responseCode = "403", description = "Seul le vendeur peut consulter ces demandes"),
            @ApiResponse(responseCode = "404", description = "Annonce introuvable")
    })
    public ResponseEntity<List<DemandeResponse>> listerParAnnonce(@AuthenticationPrincipal Jwt jwt,
                                                                  @PathVariable UUID annonceId) {
        return ResponseEntity.ok(service.listerParAnnonce(annonceId, JwtUtils.userId(jwt)));
    }

    @GetMapping("/demandes/envoyees")
    @Operation(summary = "Lister mes demandes envoyees")
    public ResponseEntity<List<DemandeResponse>> mesDemandesEnvoyees(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(service.listerEnvoyees(JwtUtils.userId(jwt)));
    }

    @GetMapping("/demandes/recues")
    @Operation(summary = "Lister les demandes recues sur mes annonces")
    public ResponseEntity<List<DemandeResponse>> mesDemandesRecues(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(service.listerRecues(JwtUtils.userId(jwt)));
    }

    @PatchMapping("/demandes/{demandeId}/accepter")
    @Operation(summary = "Accepter une demande (passe l'annonce a RESERVEE)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Demande acceptee, annonce reservee et autres demandes refusees"),
            @ApiResponse(responseCode = "400", description = "Demande deja traitee ou annonce non active"),
            @ApiResponse(responseCode = "403", description = "Seul le vendeur peut accepter"),
            @ApiResponse(responseCode = "404", description = "Demande introuvable")
    })
    public ResponseEntity<DemandeResponse> accepter(@AuthenticationPrincipal Jwt jwt,
                                                    @PathVariable UUID demandeId) {
        return ResponseEntity.ok(service.accepter(demandeId, JwtUtils.userId(jwt)));
    }

    @PatchMapping("/demandes/{demandeId}/refuser")
    @Operation(summary = "Refuser une demande")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Demande refusee"),
            @ApiResponse(responseCode = "400", description = "Demande deja traitee"),
            @ApiResponse(responseCode = "403", description = "Seul le vendeur peut refuser"),
            @ApiResponse(responseCode = "404", description = "Demande introuvable")
    })
    public ResponseEntity<DemandeResponse> refuser(@AuthenticationPrincipal Jwt jwt,
                                                   @PathVariable UUID demandeId) {
        return ResponseEntity.ok(service.refuser(demandeId, JwtUtils.userId(jwt)));
    }

    @PatchMapping("/demandes/{demandeId}/annuler")
    @Operation(summary = "Annuler sa propre demande")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Demande annulee"),
            @ApiResponse(responseCode = "400", description = "Demande deja traitee"),
            @ApiResponse(responseCode = "403", description = "Seul le demandeur peut annuler"),
            @ApiResponse(responseCode = "404", description = "Demande introuvable")
    })
    public ResponseEntity<DemandeResponse> annuler(@AuthenticationPrincipal Jwt jwt,
                                                   @PathVariable UUID demandeId) {
        return ResponseEntity.ok(service.annuler(demandeId, JwtUtils.userId(jwt)));
    }
}
