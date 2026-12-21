package tn.esprit.tsh.marketplace.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record DemandeRequest(

        @PositiveOrZero(message = "prixPropose must be positive or zero")
        BigDecimal prixPropose,

        @NotBlank(message = "message is required")
        @Size(max = 1000)
        String message
) {
}
