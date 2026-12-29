package tn.esprit.tsh.marketplace.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

@Schema(description = "Envoi d'un message dans la discussion d'une annonce")
public record MessageRequest(

        /** Requis uniquement lorsque le vendeur repond a un acheteur/interessant. */
        @Schema(description = "UUID du destinataire (requis uniquement lorsque le vendeur repond)", nullable = true)
        UUID destinataireId,

        @Schema(description = "Nom du destinataire (optionnel)", nullable = true)
        String destinataireNom,

        @Schema(description = "Contenu du message", example = "Bonjour, ce meuble est-il toujours disponible ?")
        @NotBlank(message = "contenu is required")
        @Size(max = 1000)
        String contenu
) {
}
