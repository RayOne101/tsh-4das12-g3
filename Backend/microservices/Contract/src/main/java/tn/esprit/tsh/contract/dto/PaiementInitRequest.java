package tn.esprit.tsh.contract.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import tn.esprit.tsh.contract.entity.TypePaiement;

import java.math.BigDecimal;
import java.util.UUID;

public record PaiementInitRequest(
        @NotNull(message = "contratId est obligatoire")
        UUID contratId,

        @NotNull(message = "typePaiement est obligatoire")
        TypePaiement typePaiement,

        @NotNull(message = "montant est obligatoire")
        @DecimalMin(value = "0.01", message = "montant doit etre strictement positif")
        @Digits(integer = 9, fraction = 3)
        BigDecimal montant,

        @Size(max = 120)
        String referenceTransaction
) {
}
