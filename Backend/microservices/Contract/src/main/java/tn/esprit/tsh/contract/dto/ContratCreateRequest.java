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

        // Par défaut, le locataire est le sujet du jeton. Les autres valeurs
        // facultatives servent à détecter les changements depuis la prévisualisation.
        UUID locataireId,

        UUID proprietaireId,

        @DecimalMin(value = "0.01", message = "loyerMensuel doit etre strictement positif")
        @Digits(integer = 9, fraction = 3, message = "loyerMensuel accepte 9 chiffres et 3 decimales au maximum")
        BigDecimal loyerMensuel,

        @DecimalMin(value = "0.00", message = "depotGarantie doit etre positif ou nul")
        @Digits(integer = 9, fraction = 3, message = "depotGarantie accepte 9 chiffres et 3 decimales au maximum")
        BigDecimal depotGarantie,

        @NotNull(message = "dateDebut est obligatoire")
        LocalDate dateDebut,

        @NotNull(message = "dateFin est obligatoire")
        LocalDate dateFin
) {
}
