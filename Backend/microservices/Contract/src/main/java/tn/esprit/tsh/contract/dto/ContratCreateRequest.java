package tn.esprit.tsh.contract.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record ContratCreateRequest(
        @NotNull(message = "logementId est obligatoire")
        UUID logementId,

        @NotNull(message = "locataireId est obligatoire")
        UUID locataireId,

        @NotNull(message = "proprietaireId est obligatoire")
        UUID proprietaireId,

        @NotNull(message = "loyerMensuel est obligatoire")
        @DecimalMin(value = "0.01", message = "loyerMensuel doit etre strictement positif")
        @Digits(integer = 9, fraction = 3)
        BigDecimal loyerMensuel,

        @NotNull(message = "depotGarantie est obligatoire")
        @DecimalMin(value = "0.00", message = "depotGarantie doit etre positif ou nul")
        @Digits(integer = 9, fraction = 3)
        BigDecimal depotGarantie,

        @NotNull(message = "dateDebut est obligatoire")
        LocalDate dateDebut,

        @NotNull(message = "dateFin est obligatoire")
        LocalDate dateFin
) {
}
