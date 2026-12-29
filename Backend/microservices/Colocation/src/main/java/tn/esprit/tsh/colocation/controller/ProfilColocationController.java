package tn.esprit.tsh.colocation.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.tsh.colocation.dto.ProfilColocationDTO;
import tn.esprit.tsh.colocation.exception.ErrorResponse;
import tn.esprit.tsh.colocation.service.IProfilColocationService;

import java.util.UUID;

/** Critères de colocation de l'utilisateur connecté, nécessaires au matching. */
@Tag(name = "Profil", description = "Criteres utilises par le matching")
@ApiResponse(responseCode = "401", description = "Jeton absent, invalide ou expire", content = @Content)
@RestController
@RequestMapping("/api/colocations/profil")
public class ProfilColocationController {

    private final IProfilColocationService profilService;

    public ProfilColocationController(IProfilColocationService profilService) {
        this.profilService = profilService;
    }

    /** Retourne le profil de l'utilisateur connecté (404 s'il n'existe pas encore). */
    @GetMapping
    @Operation(summary = "Consulter ses criteres")
    @ApiResponse(responseCode = "200", description = "Criteres trouves")
    @ApiResponse(responseCode = "404", description = "Criteres pas encore remplis",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<ProfilColocationDTO> getProfil(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(profilService.getProfil(UUID.fromString(jwt.getSubject())));
    }

    /** Crée ou remplace le profil de l'utilisateur connecté. */
    @PutMapping
    @Operation(summary = "Creer ou remplacer ses criteres")
    @ApiResponse(responseCode = "200", description = "Criteres enregistres")
    @ApiResponse(responseCode = "400", description = "Donnees invalides",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<ProfilColocationDTO> enregistrerProfil(
            @Valid @RequestBody ProfilColocationDTO dto,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(profilService.enregistrerProfil(dto, UUID.fromString(jwt.getSubject())));
    }
}
