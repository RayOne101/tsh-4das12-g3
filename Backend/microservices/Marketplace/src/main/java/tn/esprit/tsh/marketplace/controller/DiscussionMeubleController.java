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
import tn.esprit.tsh.marketplace.dto.DiscussionSummaryResponse;
import tn.esprit.tsh.marketplace.dto.MessageRequest;
import tn.esprit.tsh.marketplace.dto.MessageResponse;
import tn.esprit.tsh.marketplace.service.IDiscussionMeubleService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/meubles")
@Tag(name = "Discussions meubles", description = "Messagerie directe entre acheteur/interessant et vendeur (don, echange, questions)")
@ApiResponse(responseCode = "401", description = "Jeton JWT manquant ou invalide")
public class DiscussionMeubleController {

    private final IDiscussionMeubleService service;

    public DiscussionMeubleController(IDiscussionMeubleService service) {
        this.service = service;
    }

    @PostMapping("/annonces/{annonceId}/messages")
    @Operation(summary = "Envoyer un message dans la discussion d'une annonce")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Message envoye"),
            @ApiResponse(responseCode = "400", description = "Contenu vide ou destinataire manquant"),
            @ApiResponse(responseCode = "403", description = "Seul l'acheteur peut demarrer la discussion"),
            @ApiResponse(responseCode = "404", description = "Annonce introuvable")
    })
    public ResponseEntity<MessageResponse> envoyer(@AuthenticationPrincipal Jwt jwt,
                                                   @PathVariable UUID annonceId,
                                                   @Valid @RequestBody MessageRequest dto) {
        MessageResponse res = service.envoyer(
                annonceId, JwtUtils.userId(jwt), JwtUtils.nomUtilisateur(jwt), dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(res);
    }

    @GetMapping("/annonces/{annonceId}/messages")
    @Operation(summary = "Lire l'historique d'une discussion sur une annonce")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Historique de la discussion"),
            @ApiResponse(responseCode = "400", description = "Parametre interlocuteurId manquant cote vendeur"),
            @ApiResponse(responseCode = "404", description = "Annonce introuvable")
    })
    public ResponseEntity<List<MessageResponse>> conversation(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID annonceId,
            @RequestParam(required = false) UUID interlocuteurId) {
        return ResponseEntity.ok(service.listerConversation(
                annonceId, JwtUtils.userId(jwt), interlocuteurId));
    }

    @GetMapping("/discussions")
    @Operation(summary = "Lister toutes mes discussions Marketplace")
    public ResponseEntity<List<DiscussionSummaryResponse>> mesDiscussions(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(service.listerDiscussions(JwtUtils.userId(jwt)));
    }
}
