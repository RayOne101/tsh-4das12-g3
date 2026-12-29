package tn.esprit.tsh.colocation.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.tsh.colocation.dto.SuggestionResponseDTO;
import tn.esprit.tsh.colocation.exception.ErrorResponse;
import tn.esprit.tsh.colocation.service.ISuggestionService;

import java.util.List;
import java.util.UUID;

/** Suggestions de compatibilité de l'utilisateur connecté (COL-04). */
@Tag(name = "Suggestions", description = "Annonces compatibles, triees par score")
@ApiResponse(responseCode = "401", description = "Jeton absent, invalide ou expire", content = @Content)
@RestController
@RequestMapping("/api/colocations/suggestions")
public class SuggestionController {

    private final ISuggestionService suggestionService;

    public SuggestionController(ISuggestionService suggestionService) {
        this.suggestionService = suggestionService;
    }

    /** Retourne les annonces compatibles, triées par score (404 si le profil n'est pas renseigné). */
    @GetMapping
    @Operation(summary = "Lister ses suggestions")
    @ApiResponse(responseCode = "200", description = "Suggestions, de la plus a la moins compatible")
    @ApiResponse(responseCode = "404", description = "Criteres pas encore remplis",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<List<SuggestionResponseDTO>> listerSuggestions(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(suggestionService.listerSuggestions(UUID.fromString(jwt.getSubject())));
    }
}
