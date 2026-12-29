package tn.esprit.tsh.colocation.service;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tn.esprit.tsh.colocation.client.ProfilUtilisateur;
import tn.esprit.tsh.colocation.client.UserClient;

/** Récupère le nom de l'utilisateur connecté auprès du microservice User. */
@Slf4j
@Service
public class AnnuaireUtilisateurs {

    private final UserClient userClient;

    public AnnuaireUtilisateurs(UserClient userClient) {
        this.userClient = userClient;
    }

    /**
     * Retourne le nom, ou {@code null} si le microservice User est indisponible :
     * une panne de User ne doit pas empêcher d'envoyer une demande.
     */
    public String nomUtilisateurConnecte() {
        try {
            ProfilUtilisateur profil = userClient.getMonProfil();
            return profil == null ? null : profil.nom();
        } catch (FeignException e) {
            log.warn("Microservice User indisponible, demande enregistree sans nom : {}", e.getMessage());
            return null;
        }
    }
}
