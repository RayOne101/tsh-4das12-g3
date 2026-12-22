package tn.esprit.tsh.marketplace.dto;

import jakarta.validation.constraints.NotNull;
import tn.esprit.tsh.marketplace.entity.StatutMeuble;

public record StatutRequest(
        @NotNull(message = "statut is required")
        StatutMeuble statut
) {
}
