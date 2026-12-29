package tn.esprit.tsh.user.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.user.dto.InscriptionRequest;
import tn.esprit.tsh.user.entity.RoleType;
import tn.esprit.tsh.user.exception.ConflictException;

@Component
class KeycloakRegistration {

    private static final Logger LOG = LoggerFactory.getLogger(KeycloakRegistration.class);
    private static final String USER_PATH = "/admin/realms/{realm}/users/{subject}";

    private final RestClient client;
    private final String realm;
    private final String clientId;
    private final String secret;
    private final KeycloakAdminService admin;

    @org.springframework.beans.factory.annotation.Autowired
    KeycloakRegistration(RestClient.Builder builder, KeycloakAdminService admin,
                         @Value("${keycloak.admin.base-url}") String url,
                         @Value("${keycloak.admin.realm}") String realm,
                         @Value("${keycloak.admin.client-id}") String clientId,
                         @Value("${keycloak.admin.client-secret}") String secret) {
        this(createClient(builder, url), admin, realm, clientId, secret);
    }

    private static RestClient createClient(RestClient.Builder builder, String url) {
        var httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        return builder.baseUrl(url).requestFactory(requestFactory).build();
    }

    KeycloakRegistration(RestClient client, KeycloakAdminService admin, String realm, String clientId, String secret) {
        this.client = client;
        this.realm = realm;
        this.clientId = clientId;
        this.secret = secret;
        this.admin = admin;
    }

    PendingAccount create(InscriptionRequest request) {
        String token = serviceToken();
        String[] names = request.nom().split("\\s+", 2);
        Map<String, Object> user = Map.of(
                "username", request.email(), "email", request.email(),
                "firstName", names[0], "lastName", names.length == 2 ? names[1] : names[0],
                "enabled", false,
                "credentials", List.of(Map.of("type", "password", "value", request.password(), "temporary", false)));
        URI location;
        try {
            location = client.post().uri("/admin/realms/{realm}/users", realm)
                    .headers(headers -> headers.setBearerAuth(token))
                    .contentType(MediaType.APPLICATION_JSON).body(user)
                    .retrieve().toBodilessEntity().getHeaders().getLocation();
        } catch (RestClientResponseException error) {
            if (error.getStatusCode() == HttpStatus.CONFLICT) {
                throw new ConflictException("Cette adresse e-mail est déjà utilisée.");
            }
            if (error.getStatusCode() == HttpStatus.BAD_REQUEST) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Vérifie les coordonnées et les critères du mot de passe.");
            }
            throw unavailable();
        } catch (RestClientException error) {
            throw unavailable();
        }
        if (location == null || location.getPath() == null || location.getPath().endsWith("/")) {
            throw unavailable();
        }
        String path = location.getPath();
        return new PendingAccount(path.substring(path.lastIndexOf('/') + 1), token);
    }

    void activate(PendingAccount account, RoleType role) {
        try {
            String mappings = USER_PATH + "/role-mappings/realm";
            List<RealmRole> roles = client.get().uri(mappings + "/available", realm, account.subject())
                    .headers(headers -> headers.setBearerAuth(account.token()))
                    .retrieve().body(new ParameterizedTypeReference<List<RealmRole>>() {});
            if (roles == null) {
                throw unavailable();
            }
            var availableRole = roles.stream().filter(candidate -> role.name().equals(candidate.name())).findFirst();
            if (availableRole.isPresent()) {
                client.post().uri(mappings, realm, account.subject())
                        .headers(headers -> headers.setBearerAuth(account.token()))
                        .contentType(MediaType.APPLICATION_JSON).body(List.of(availableRole.get()))
                        .retrieve().toBodilessEntity();
            }
            verifyRole(account, role, mappings);
            client.put().uri(USER_PATH, realm, account.subject())
                    .headers(headers -> headers.setBearerAuth(account.token()))
                    .contentType(MediaType.APPLICATION_JSON).body(Map.of("enabled", true))
                    .retrieve().toBodilessEntity();
        } catch (RestClientException error) {
            throw unavailable();
        }
    }

    private void verifyRole(PendingAccount account, RoleType role, String mappings) {
        List<RealmRole> assigned = client.get().uri(mappings + "/composite", realm, account.subject())
                .headers(headers -> headers.setBearerAuth(account.token()))
                .retrieve().body(new ParameterizedTypeReference<List<RealmRole>>() {});
        if (assigned == null || assigned.stream().noneMatch(candidate -> role.name().equals(candidate.name()))) {
            LOG.warn("Rôle Keycloak indisponible pour l'inscription : {}", role);
            throw unavailable();
        }
    }

    void discard(PendingAccount account) {
        try {
            client.delete().uri(USER_PATH, realm, account.subject())
                    .headers(headers -> headers.setBearerAuth(account.token()))
                    .retrieve().toBodilessEntity();
        } catch (RestClientException cleanupFailure) {
            LOG.error("Impossible de supprimer le compte Keycloak incomplet {}", account.subject());
        }
    }

    private String serviceToken() {
        if (secret.isBlank()) {
            // Existing installations already use this provisioning client for multipart signups.
            // Never retry a rejected service credential with a more privileged token.
            return admin.obtenirTokenAdmin();
        }
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        try {
            var response = client.post().uri("/realms/{realm}/protocol/openid-connect/token", realm)
                    .headers(headers -> headers.setBasicAuth(clientId, secret))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                    .retrieve().body(AccessToken.class);
            if (response != null && response.access_token() != null) {
                return response.access_token();
            }
        } catch (RestClientException error) {
            throw unavailable();
        }
        throw unavailable();
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "L'inscription est indisponible pour le moment.");
    }

    record PendingAccount(String subject, String token) {}
    private record RealmRole(String id, String name) {}
    private record AccessToken(String access_token) {}
}
