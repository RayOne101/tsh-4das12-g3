package tn.esprit.tsh.marketplace.controller;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Map;
import java.util.UUID;

final class JwtUtils {

    private JwtUtils() {
    }

    static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    static String nomUtilisateur(Jwt jwt) {
        String name = jwt.getClaimAsString("name");
        return name != null && !name.isBlank() ? name : jwt.getClaimAsString("preferred_username");
    }

    static boolean estAdmin(Jwt jwt) {
        Map<String, Object> realm = jwt.getClaimAsMap("realm_access");
        return realm != null && realm.get("roles") instanceof List<?> roles && roles.contains("ROLE_ADMIN");
    }
}
