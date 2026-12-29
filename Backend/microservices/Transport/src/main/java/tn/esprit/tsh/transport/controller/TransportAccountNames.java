package tn.esprit.tsh.transport.controller;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import tn.esprit.tsh.transport.integration.UserProfileClient;

@Component
class TransportAccountNames {
    private static final Logger log = LoggerFactory.getLogger(TransportAccountNames.class);

    private final UserProfileClient profiles;

    TransportAccountNames(UserProfileClient profiles) {
        this.profiles = profiles;
    }

    String resolve(Jwt jwt, String fallback) {
        try {
            var profile = profiles.currentProfile("Bearer " + jwt.getTokenValue());
            String name = profile == null ? null : usableName(profile.nom());
            if (name != null) {
                return name;
            }
        } catch (FeignException unavailable) {
            log.debug("Profil User indisponible pendant la résolution du nom (statut {}).", unavailable.status());
        }
        String tokenName = usableName(jwt.getClaimAsString("name"));
        return tokenName == null ? fallback : tokenName;
    }

    private static String usableName(String name) {
        return name == null || name.isBlank() || name.length() > 255 ? null : name.strip();
    }
}
