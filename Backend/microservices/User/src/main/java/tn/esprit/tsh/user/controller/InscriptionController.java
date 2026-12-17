package tn.esprit.tsh.user.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.tsh.user.dto.InscriptionRequest;
import tn.esprit.tsh.user.dto.UtilisateurResponse;
import tn.esprit.tsh.user.service.InscriptionService;

@RestController
public class InscriptionController {

    private final InscriptionService inscriptions;

    public InscriptionController(InscriptionService inscriptions) {
        this.inscriptions = inscriptions;
    }

    @PostMapping("/api/utilisateurs/inscriptions")
    @ResponseStatus(HttpStatus.CREATED)
    public UtilisateurResponse inscrire(@Valid @RequestBody InscriptionRequest request) {
        return inscriptions.inscrire(request);
    }
}
