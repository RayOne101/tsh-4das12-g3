package tn.esprit.tsh.communication.controller;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tn.esprit.tsh.communication.service.Messagerie;
import tn.esprit.tsh.communication.service.Messagerie.Notification;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final Messagerie service;

    public NotificationController(Messagerie service) { this.service = service; }

    @GetMapping
    public List<Notification> lister(@AuthenticationPrincipal Jwt jwt) {
        return service.notifications(UUID.fromString(jwt.getSubject()));
    }

    @PatchMapping("/{id}/lu")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void lire(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        service.lire(UUID.fromString(jwt.getSubject()), id);
    }
}
