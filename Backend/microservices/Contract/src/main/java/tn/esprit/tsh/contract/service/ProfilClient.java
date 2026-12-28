package tn.esprit.tsh.contract.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.UUID;

@Component
public class ProfilClient {
    public record Profil(String nom, String telephone) {}
    private final RestClient client;

    public ProfilClient(RestClient.Builder builder, @Value("${profil.url}") String url) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(3000);
        client = builder.baseUrl(url).requestFactory(factory).build();
    }

    // Chaque partie fournit uniquement son propre profil lors de son intervention.
    public Profil courant(UUID sujet) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)
                || !sujet.toString().equals(jwt.getSubject())) {
            return new Profil(null, null);
        }
        try {
            Profil profil = client.get().uri("/api/utilisateurs/me")
                    .headers(headers -> headers.setBearerAuth(jwt.getTokenValue()))
                    .retrieve().body(Profil.class);
            if (profil != null) return profil;
        } catch (RestClientException unavailable) {
            // Le formulaire PDF reste remplissable si User est temporairement indisponible.
        }
        return new Profil(jwt.getClaimAsString("name"), null);
    }
}
