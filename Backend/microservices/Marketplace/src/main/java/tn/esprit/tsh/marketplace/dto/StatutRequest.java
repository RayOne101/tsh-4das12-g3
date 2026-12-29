package tn.esprit.tsh.marketplace.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import tn.esprit.tsh.marketplace.entity.StatutMeuble;

@Schema(description = "Changement de statut d'une annonce (ACTIVE, RESERVEE, VENDUE)")
public record StatutRequest(
        @Schema(description = "Nouveau statut", example = "RESERVEE")
        @NotNull(message = "statut is required")
        StatutMeuble statut
) {
}
