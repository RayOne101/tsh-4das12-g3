package tn.esprit.tsh.contract.dto;

import tn.esprit.tsh.contract.entity.RecuPaiement;

import java.time.LocalDate;
import java.util.UUID;

public record RecuPaiementResponse(
        UUID id,
        UUID paiementId,
        String numeroRecu,
        String urlPdfMinio,
        LocalDate dateGeneration
) {
    public static RecuPaiementResponse from(RecuPaiement recu) {
        return new RecuPaiementResponse(
                recu.getId(),
                recu.getPaiementId(),
                recu.getNumeroRecu(),
                recu.getUrlPdfMinio(),
                recu.getDateGeneration()
        );
    }
}
