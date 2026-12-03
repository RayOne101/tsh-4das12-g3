package tn.esprit.tsh.contract.controller;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Map;
import java.util.UUID;

final class JwtUserHelper {

    private JwtUserHelper() {
    }

    static UUID extractUserId(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
            throw new IllegalArgumentException("Jeton JWT sans identifiant utilisateur (sub)");
        }
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Identifiant utilisateur JWT (sub) invalide: " + jwt.getSubject());
        }
    }

    static boolean isAdmin(Jwt jwt) {
        if (jwt == null) {
            return false;
        }
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        return realmAccess != null
                && realmAccess.get("roles") instanceof List<?> roles
                && roles.contains("ROLE_ADMIN");
    }
}
