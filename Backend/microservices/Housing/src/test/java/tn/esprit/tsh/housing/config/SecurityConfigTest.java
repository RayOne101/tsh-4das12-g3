package tn.esprit.tsh.housing.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityConfigTest {

    private final JwtAuthenticationConverter converter = new SecurityConfig().jwtAuthenticationConverter();

    private Jwt jwt(Map<String, Object> claims) {
        Jwt.Builder builder = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60));
        claims.forEach(builder::claim);
        return builder.build();
    }

    @Test
    void mapsRealmAccessRolesToGrantedAuthorities() {
        Jwt jwt = jwt(Map.of("realm_access", Map.of("roles", List.of("ROLE_ADMIN", "ROLE_USER"))));
        var authentication = converter.convert(jwt);
        assertNotNull(authentication);
        List<String> authorities = authentication.getAuthorities().stream()
                .map(a -> a.getAuthority()).toList();
        assertTrue(authorities.contains("ROLE_ADMIN"));
        assertTrue(authorities.contains("ROLE_USER"));
        assertEquals(2, authorities.size());
    }

    @Test
    void missingOrMalformedRealmAccessGivesNoAuthorities() {
        var withoutClaim = converter.convert(jwt(Map.of()));
        assertNotNull(withoutClaim);
        assertTrue(withoutClaim.getAuthorities().isEmpty());

        var malformed = converter.convert(jwt(Map.of("realm_access", Map.of("roles", "ROLE_ADMIN"))));
        assertNotNull(malformed);
        assertTrue(malformed.getAuthorities().isEmpty());
    }
}
