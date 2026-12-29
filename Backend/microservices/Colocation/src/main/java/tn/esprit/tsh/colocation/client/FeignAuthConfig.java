package tn.esprit.tsh.colocation.client;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Transmet au microservice User le jeton JWT reçu par Colocation.
 *
 * <p>Sans annotation {@code @Configuration} : cette classe ne s'applique ainsi qu'à
 * {@link UserClient}, qui la référence.</p>
 */
public class FeignAuthConfig {

    @Bean
    RequestInterceptor relaisJeton() {
        return requete -> {
            if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jeton) {
                requete.header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton.getToken().getTokenValue());
            }
        };
    }
}
