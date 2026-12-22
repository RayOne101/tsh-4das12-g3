package tn.esprit.tsh.colocation.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.tsh.colocation.dto.SuggestionResponseDTO;
import tn.esprit.tsh.colocation.service.ISuggestionService;

import java.util.List;
import java.util.UUID;

/** Suggestions de compatibilité de l'utilisateur connecté (COL-04). */
@RestController
@RequestMapping("/api/colocations/suggestions")
public class SuggestionController {

    private final ISuggestionService suggestionService;

    public SuggestionController(ISuggestionService suggestionService) {
        this.suggestionService = suggestionService;
    }

    /** Retourne les annonces compatibles, triées par score (404 si le profil n'est pas renseigné). */
    @GetMapping
    public ResponseEntity<List<SuggestionResponseDTO>> listerSuggestions(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(suggestionService.listerSuggestions(UUID.fromString(jwt.getSubject())));
    }
}
