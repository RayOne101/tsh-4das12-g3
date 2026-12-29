package tn.esprit.tsh.communication.controller;

import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tn.esprit.tsh.communication.service.Messagerie;
import tn.esprit.tsh.communication.service.Messagerie.*;

@RestController
@RequestMapping("/api/conversations")
public class ConversationController {
    private final Messagerie service;

    public ConversationController(Messagerie service) { this.service = service; }

    public record Ouverture(@NotNull UUID destinataireId) {}
    public record Envoi(@NotBlank @Size(max = 4000) String contenu) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Conversation ouvrir(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Ouverture demande) {
        return service.ouvrir(UUID.fromString(jwt.getSubject()), demande.destinataireId());
    }

    @GetMapping
    public List<Conversation> lister(@AuthenticationPrincipal Jwt jwt) {
        return service.lister(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/{id}/messages")
    public List<Message> historique(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.historique(UUID.fromString(jwt.getSubject()), id);
    }

    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public Message envoyer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Envoi demande) {
        return service.envoyer(UUID.fromString(jwt.getSubject()), id, demande.contenu().strip());
    }
}
