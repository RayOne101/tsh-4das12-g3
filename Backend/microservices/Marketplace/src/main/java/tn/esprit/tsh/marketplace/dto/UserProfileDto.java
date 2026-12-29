package tn.esprit.tsh.marketplace.dto;

import java.util.UUID;

/** Profil utilisateur recupere de maniere synchrone depuis le microservice User. */
public record UserProfileDto(
        UUID id,
        String nom,
        String email,
        String telephone,
        String role,
        Boolean verifie,
        String photoUrl
) {
}
