package tn.esprit.tsh.marketplace.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Demande d'achat, de reservation ou d'echange sur une annonce")
public record DemandeRequest(

        @Schema(description = "Prix propose en TND (optionnel)", example = "390", nullable = true)
        @PositiveOrZero(message = "prixPropose must be positive or zero")
        BigDecimal prixPropose,

        @Schema(description = "Message optionnel adresse au vendeur", example = "Demande envoyee pour ce meuble", nullable = true)
        @Size(max = 1000)
        String message
) {
}
