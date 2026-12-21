package tn.esprit.tsh.contract.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import tn.esprit.tsh.contract.entity.StatutPaiement;

import java.math.BigDecimal;

public record PaiementWebhookRequest(
        @NotBlank(message = "referenceTransaction est obligatoire")
        String referenceTransaction,

        @NotNull(message = "statut est obligatoire")
        StatutPaiement statut,
        BigDecimal montant,
        String devise
) {
    public PaiementWebhookRequest(String referenceTransaction, StatutPaiement statut) {
        this(referenceTransaction, statut, null, null);
    }
}
