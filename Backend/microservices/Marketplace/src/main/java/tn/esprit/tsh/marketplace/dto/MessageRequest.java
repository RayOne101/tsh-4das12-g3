package tn.esprit.tsh.marketplace.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record MessageRequest(

        /** Requis uniquement lorsque le vendeur repond a un acheteur/interessant. */
        UUID destinataireId,

        String destinataireNom,

        @NotBlank(message = "contenu is required")
        @Size(max = 1000)
        String contenu
) {
}
