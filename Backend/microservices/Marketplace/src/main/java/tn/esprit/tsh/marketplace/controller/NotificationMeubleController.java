package tn.esprit.tsh.marketplace.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tn.esprit.tsh.marketplace.dto.NotificationResponse;
import tn.esprit.tsh.marketplace.service.INotificationMeubleService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/meubles/notifications")
@Tag(name = "Notifications meubles", description = "Notifications temps reel pour messages, demandes et paiements Marketplace")
public class NotificationMeubleController {

    private final INotificationMeubleService service;

    public NotificationMeubleController(INotificationMeubleService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Lister mes notifications Marketplace")
    public ResponseEntity<List<NotificationResponse>> lister(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(service.lister(JwtUtils.userId(jwt)));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Compter mes notifications non lues")
    public ResponseEntity<Map<String, Long>> unreadCount(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(Map.of("count", service.compterNonLues(JwtUtils.userId(jwt))));
    }

    @PatchMapping("/{id}/lire")
    @Operation(summary = "Marquer une notification comme lue")
    public ResponseEntity<NotificationResponse> marquerLue(@AuthenticationPrincipal Jwt jwt,
                                                           @PathVariable UUID id) {
        return ResponseEntity.ok(service.marquerLue(id, JwtUtils.userId(jwt)));
    }

    @PatchMapping("/lire-tout")
    @Operation(summary = "Marquer toutes mes notifications comme lues")
    public ResponseEntity<Map<String, Integer>> marquerToutesLues(@AuthenticationPrincipal Jwt jwt) {
        int updated = service.marquerToutesLues(JwtUtils.userId(jwt));
        return ResponseEntity.ok(Map.of("updated", updated));
    }
}
