package tn.esprit.tsh.user.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.user.exception.ConflictException;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * Client minimal vers l'API Admin de Keycloak pour creer un compte utilisateur
 * lors de l'inscription depuis le frontend.
 */
@Service
public class KeycloakAdminService {

    private final RestClient restClient;
    private final String keycloakUrl;
    private final String realm;
    private final String adminUsername;
    private final String adminPassword;

    public KeycloakAdminService(
            @Value("${keycloak.url:http://localhost:8085}") String keycloakUrl,
            @Value("${keycloak.realm:tsh}") String realm,
            @Value("${keycloak.admin-username:admin}") String adminUsername,
            @Value("${keycloak.admin-password:admin}") String adminPassword) {
        this.restClient = RestClient.create();
        this.keycloakUrl = keycloakUrl.replaceAll("/+$", "");
        this.realm = realm;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    /**
     * Cree l'utilisateur dans Keycloak avec son mot de passe et retourne son keycloakId (UUID).
     */
    public String creerUtilisateur(String nom, String email, String password) {
        return creerUtilisateur(nom, email, password, null);
    }

    /**
     * Cree l'utilisateur dans Keycloak avec son mot de passe, lui attribue un role realm optionnel,
     * et retourne son keycloakId (UUID).
     */
    @SuppressWarnings("unchecked")
    public String creerUtilisateur(String nom, String email, String password, String realmRoleName) {
        String adminToken = obtenirTokenAdmin();

        String[] parts = nom.trim().split("\\s+", 2);
        String firstName = parts[0];
        String lastName = parts.length > 1 ? parts[1] : "";

        Map<String, Object> payload = Map.of(
                "username", email,
                "email", email,
                "firstName", firstName,
                "lastName", lastName,
                "enabled", true,
                "emailVerified", true,
                "credentials", List.of(Map.of(
                        "type", "password",
                        "value", password,
                        "temporary", false))
        );

        String userId;
        try {
            ResponseEntity<Void> response = restClient.post()
                    .uri(keycloakUrl + "/admin/realms/" + realm + "/users")
                    .header("Authorization", "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();

            URI location = response.getHeaders().getLocation();
            if (location == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Keycloak n'a pas retourne l'identifiant utilisateur");
            }
            String path = location.getPath();
            userId = path.substring(path.lastIndexOf('/') + 1);
        } catch (HttpClientErrorException.Conflict e) {
            throw new ConflictException("Un compte existe deja avec cette adresse email");
        } catch (HttpClientErrorException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Creation du compte refusee par Keycloak");
        } catch (ConflictException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Serveur d'authentification Keycloak indisponible", e);
        }

        if (realmRoleName != null && !realmRoleName.isBlank() && !"ROLE_USER".equals(realmRoleName)) {
            try {
                Map<String, Object> roleObj = restClient.get()
                        .uri(keycloakUrl + "/admin/realms/" + realm + "/roles/" + realmRoleName)
                        .header("Authorization", "Bearer " + adminToken)
                        .retrieve()
                        .body(Map.class);
                if (roleObj != null) {
                    restClient.post()
                            .uri(keycloakUrl + "/admin/realms/" + realm + "/users/" + userId + "/role-mappings/realm")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(List.of(roleObj))
                            .retrieve()
                            .toBodilessEntity();
                }
            } catch (Exception e) {
                // Keep created user even if optional role mapping fails
            }
        }
        return userId;
    }

    /**
     * Met a jour l'email et le username dans Keycloak lors de la modification du profil.
     */
    public void mettreAJourEmail(String keycloakId, String nouvelEmail) {
        if (keycloakId == null || keycloakId.isBlank() || nouvelEmail == null || nouvelEmail.isBlank()) {
            return;
        }
        String adminToken = obtenirTokenAdmin();
        String email = nouvelEmail.trim().toLowerCase();
        Map<String, Object> payload = Map.of(
                "username", email,
                "email", email,
                "emailVerified", true
        );
        try {
            restClient.put()
                    .uri(keycloakUrl + "/admin/realms/" + realm + "/users/" + keycloakId)
                    .header("Authorization", "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.Conflict e) {
            throw new ConflictException("Un compte existe deja avec cette adresse email");
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Impossible de synchroniser l'email avec Keycloak", e);
        }
    }

    /**
     * Declenche l'envoi de l'email de reinitialisation de mot de passe via Keycloak (SMTP/Mailpit).
     * Retourne sans erreur si l'email est inconnu pour ne pas divulguer l'existence du compte.
     */
    @SuppressWarnings("unchecked")
    public void envoyerLienReinitialisation(String emailInput) {
        if (emailInput == null || emailInput.isBlank()) {
            return;
        }
        String email = emailInput.trim().toLowerCase();
        String adminToken = obtenirTokenAdmin();
        try {
            List<Map<String, Object>> users = restClient.get()
                    .uri(keycloakUrl + "/admin/realms/" + realm + "/users?email=" + email + "&exact=true")
                    .header("Authorization", "Bearer " + adminToken)
                    .retrieve()
                    .body(List.class);
            if (users == null || users.isEmpty()) {
                return;
            }
            Object id = users.get(0).get("id");
            if (!(id instanceof String userId) || userId.isBlank()) {
                return;
            }
            restClient.put()
                    .uri(keycloakUrl + "/admin/realms/" + realm + "/users/" + userId + "/execute-actions-email")
                    .header("Authorization", "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(List.of("UPDATE_PASSWORD"))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Impossible d'envoyer l'email de reinitialisation", e);
        }
    }

    @SuppressWarnings("unchecked")
    private String obtenirTokenAdmin() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "password");
        form.add("client_id", "admin-cli");
        form.add("username", adminUsername);
        form.add("password", adminPassword);

        try {
            Map<String, Object> body = restClient.post()
                    .uri(keycloakUrl + "/realms/master/protocol/openid-connect/token")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(Map.class);
            if (body == null || !(body.get("access_token") instanceof String token)) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Token admin Keycloak introuvable");
            }
            return token;
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Serveur d'authentification Keycloak indisponible", e);
        }
    }
}
