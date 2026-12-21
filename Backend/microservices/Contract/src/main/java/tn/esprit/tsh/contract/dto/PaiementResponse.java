package tn.esprit.tsh.contract.dto;

import tn.esprit.tsh.contract.entity.Paiement;
import tn.esprit.tsh.contract.entity.RecuPaiement;
import tn.esprit.tsh.contract.entity.StatutPaiement;
import tn.esprit.tsh.contract.entity.TypePaiement;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record PaiementResponse(
        UUID id,
        UUID contratId,
        UUID payeurId,
        UUID destinataireId,
        BigDecimal montant,
        TypePaiement typePaiement,
        String referenceTransaction,
        LocalDateTime datePaiement,
        StatutPaiement statut,
        RecuPaiementResponse recu,
        String modePaiement,
        String urlPaiement
) {
    public static PaiementResponse from(Paiement p, RecuPaiement recu) {
        return new PaiementResponse(
                p.getId(),
                p.getContratId(),
                p.getPayeurId(),
                p.getDestinataireId(),
                p.getMontant(),
                p.getTypePaiement(),
                p.getReferenceTransaction(),
                p.getDatePaiement(),
                p.getStatut(),
                recu != null ? RecuPaiementResponse.from(recu) : null,
                p.getModePaiement(),
                p.getStatut() == StatutPaiement.EN_ATTENTE ? p.getUrlPaiement() : null
        );
    }
}
