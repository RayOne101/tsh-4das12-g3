package tn.esprit.tsh.colocation.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.util.List;
import java.util.Map;

/**
 * Configuration de la securite du microservice Colocation.
 *
 * <p>Le microservice ne gere pas l'authentification lui-meme : il fait confiance
 * aux jetons JWT (JSON Web Token) emis par Keycloak. Spring Security joue le role
 * de "resource server" OAuth2 : il intercepte chaque requete, verifie la signature
 * et la validite du jeton aupres de Keycloak, puis laisse (ou refuse) l'acces.</p>
 *
 * <p>Keycloak place les roles dans le champ "realm_access.roles" (et non dans
 * "scope"). Le {@link JwtAuthenticationConverter} ci-dessous lit ce champ et le
 * transforme en authorities Spring, ce qui permet d'utiliser hasRole("ADMIN") si
 * besoin, sans configuration supplementaire.</p>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
     * Chaine de filtres de securite appliquee a toutes les requetes HTTP.
     *
     * @param http objet de configuration fourni par Spring Security
     * @return la chaine de filtres construite
     * @throws Exception en cas d'erreur de configuration
     */
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                // API REST sans etat : on desactive la protection CSRF (inutile sans cookie de session).
                .csrf(AbstractHttpConfigurer::disable)
                // Aucune session HTTP conservee : chaque requete doit presenter son propre JWT.
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Les requetes "preflight" CORS (methode OPTIONS) doivent toujours passer.
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // Documentation OpenAPI/Swagger et endpoints de supervision : accessibles sans JWT.
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/actuator/**").permitAll()
                        // Toutes les routes de l'API Colocation exigent un JWT valide.
                        // Les regles d'autorisation metier (qui a le droit de faire quoi) restent dans les services.
                        .requestMatchers("/api/**").authenticated()
                        // Toute autre route non couverte ci-dessus exige egalement une authentification.
                        .anyRequest().authenticated())
                // Active la validation des JWT et branche le convertisseur de roles Keycloak.
                .oauth2ResourceServer(o -> o.jwt(jwt -> jwt
                        .jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .build();
    }

    /**
     * Convertisseur qui transforme les roles Keycloak en authorities Spring.
     *
     * <p>Keycloak renvoie les roles dans "realm_access.roles". On les lit et on les
     * expose tels quels (ex. "ADMIN"). Spring ajoute automatiquement le prefixe
     * "ROLE_" lors de l'evaluation de hasRole("ADMIN"), il ne faut donc pas
     * l'ajouter ici sous peine d'obtenir "ROLE_ROLE_ADMIN".</p>
     *
     * @return le convertisseur configure
     */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Map<String, Object> realm = jwt.getClaimAsMap("realm_access");
            if (realm == null || !(realm.get("roles") instanceof List<?> roles)) {
                return List.of();
            }
            return roles.stream()
                    .<GrantedAuthority>map(role -> new SimpleGrantedAuthority(String.valueOf(role)))
                    .toList();
        });
        return converter;
    }
}