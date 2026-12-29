package tn.esprit.tsh.review.controller;

import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tn.esprit.tsh.review.service.Evaluations;
import tn.esprit.tsh.review.service.Evaluations.*;

@RestController
public class AvisController {
    private final Evaluations service;
    public AvisController(Evaluations service) { this.service = service; }

    public record Depot(@NotNull Cible typeCible, @NotNull UUID cibleId, @Min(1) @Max(5) int note,
                        @NotBlank @Size(max = 2000) String commentaire) {}
    public record Signalement(@NotNull Cible typeCible, @NotNull UUID cibleId,
                              @NotBlank @Size(max = 2000) String motif) {}
    public record Decision(@NotNull Statut statut) {}

    @PostMapping("/api/avis")
    @ResponseStatus(HttpStatus.CREATED)
    public Avis deposer(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Depot demande) {
        return service.deposer(UUID.fromString(jwt.getSubject()), demande.typeCible(), demande.cibleId(),
                demande.note(), demande.commentaire().strip());
    }

    @GetMapping("/api/avis")
    public Synthese consulter(@RequestParam Cible typeCible, @RequestParam UUID cibleId) {
        return service.consulter(typeCible, cibleId);
    }

    @DeleteMapping("/api/admin/avis/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void masquer(@PathVariable UUID id) { service.masquer(id); }

    @PostMapping("/api/reclamations")
    @ResponseStatus(HttpStatus.CREATED)
    public Reclamation signaler(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Signalement demande) {
        return service.signaler(UUID.fromString(jwt.getSubject()), demande.typeCible(), demande.cibleId(),
                demande.motif().strip());
    }

    @GetMapping("/api/reclamations")
    public List<Reclamation> mesReclamations(@AuthenticationPrincipal Jwt jwt) {
        return service.personnelles(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/api/admin/reclamations")
    public List<Reclamation> toutes() { return service.toutes(); }

    @PatchMapping("/api/admin/reclamations/{id}/statut")
    public Reclamation traiter(@PathVariable UUID id, @Valid @RequestBody Decision decision) {
        return service.traiter(id, decision.statut());
    }
}
