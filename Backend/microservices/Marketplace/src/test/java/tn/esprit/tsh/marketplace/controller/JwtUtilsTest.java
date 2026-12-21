package tn.esprit.tsh.marketplace.controller;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilsTest {

    @Test
    void nomUtilisateurFallsBackWithoutReturningNull() {
        Jwt withPreferredUsername = Jwt.withTokenValue("t")
                .header("alg", "none")
                .subject("sub-1")
                .claim("preferred_username", "alice")
                .build();
        assertEquals("alice", JwtUtils.nomUtilisateur(withPreferredUsername));

        Jwt withEmailOnly = Jwt.withTokenValue("t")
                .header("alg", "none")
                .subject("sub-2")
                .claim("email", "alice@example.com")
                .build();
        assertEquals("alice@example.com", JwtUtils.nomUtilisateur(withEmailOnly));

        Jwt withSubOnly = Jwt.withTokenValue("t")
                .header("alg", "none")
                .subject("sub-3")
                .build();
        assertEquals("sub-3", JwtUtils.nomUtilisateur(withSubOnly));
        assertNotNull(JwtUtils.nomUtilisateur(withSubOnly));
    }

    @Test
    void adminRoleDetectedWithOrWithoutRolePrefix() {
        Jwt adminWithoutPrefix = jwtWithRoles(List.of("ADMIN"));
        Jwt adminWithPrefix = jwtWithRoles(List.of("ROLE_ADMIN"));
        Jwt adminLowerMixed = jwtWithRoles(List.of("role_admin"));
        Jwt nonAdmin = jwtWithRoles(List.of("USER"));

        assertTrue(JwtUtils.estAdmin(adminWithoutPrefix));
        assertTrue(JwtUtils.estAdmin(adminWithPrefix));
        assertTrue(JwtUtils.estAdmin(adminLowerMixed));
        assertFalse(JwtUtils.estAdmin(nonAdmin));

        assertEquals("ROLE_ADMIN", JwtUtils.toGrantedAuthority("ADMIN"));
        assertEquals("ROLE_ADMIN", JwtUtils.toGrantedAuthority("ROLE_ADMIN"));
        assertEquals("ROLE_USER", JwtUtils.toGrantedAuthority("user"));
    }

    private Jwt jwtWithRoles(List<String> roles) {
        return Jwt.withTokenValue("t")
                .header("alg", "none")
                .subject("sub-1")
                .issuedAt(Instant.now())
                .claim("realm_access", Map.of("roles", roles))
                .build();
    }
}
