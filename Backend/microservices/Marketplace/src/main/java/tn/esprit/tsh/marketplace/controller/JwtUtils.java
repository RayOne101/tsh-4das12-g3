package tn.esprit.tsh.marketplace.controller;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class JwtUtils {

    private JwtUtils() {
    }

    public static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    public static String nomUtilisateur(Jwt jwt) {
        String name = firstNonBlank(
                jwt.getClaimAsString("name"),
                jwt.getClaimAsString("preferred_username"),
                jwt.getClaimAsString("email"),
                jwt.getSubject());
        return name != null ? name.trim() : "Utilisateur";
    }

    public static boolean estAdmin(Jwt jwt) {
        Map<String, Object> realm = jwt.getClaimAsMap("realm_access");
        if (realm == null || !(realm.get("roles") instanceof List<?> roles)) {
            return false;
        }
        return roles.stream()
                .filter(r -> r != null)
                .map(String::valueOf)
                .anyMatch(JwtUtils::isAdminRole);
    }

    public static boolean isAdminRole(String role) {
        String value = role == null ? "" : role.trim();
        if (value.regionMatches(true, 0, "ROLE_", 0, 5)) {
            value = value.substring(5);
        }
        return value.equalsIgnoreCase("ADMIN");
    }

    public static String toGrantedAuthority(String role) {
        String value = role == null ? "" : role.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.regionMatches(true, 0, "ROLE_", 0, 5)) {
            return "ROLE_" + value.substring(5).toUpperCase();
        }
        return "ROLE_" + value.toUpperCase();
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }
}
