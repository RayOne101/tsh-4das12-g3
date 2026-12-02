package tn.esprit.tsh.user.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.tsh.user.dto.InscriptionRequest;
import tn.esprit.tsh.user.dto.UtilisateurResponse;
import tn.esprit.tsh.user.entity.Utilisateur;
import tn.esprit.tsh.user.exception.ConflictException;
import tn.esprit.tsh.user.mapper.UtilisateurMapper;
import tn.esprit.tsh.user.repository.UtilisateurRepository;

@Service
public class InscriptionService {

    private final UtilisateurRepository users;
    private final KeycloakRegistration keycloak;

    InscriptionService(UtilisateurRepository users, KeycloakRegistration keycloak) {
        this.users = users;
        this.keycloak = keycloak;
    }

    @Transactional
    public UtilisateurResponse inscrire(InscriptionRequest request) {
        if (users.existsByEmail(request.email())) {
            throw new ConflictException("Cette adresse e-mail est déjà utilisée.");
        }
        if (request.telephone() != null && users.existsByTelephone(request.telephone())) {
            throw new ConflictException("Ce numéro de téléphone est déjà utilisé.");
        }

        var account = keycloak.create(request);
        try {
            var utilisateur = users.saveAndFlush(Utilisateur.builder()
                    .keycloakId(account.subject())
                    .nom(request.nom())
                    .email(request.email())
                    .telephone(request.telephone())
                    .role(request.role().realmRole())
                    .verifie(true)
                    .build());
            keycloak.activate(account, request.role().realmRole());
            return UtilisateurMapper.toResponse(utilisateur);
        } catch (RuntimeException failure) {
            keycloak.discard(account);
            throw failure;
        }
    }
}
