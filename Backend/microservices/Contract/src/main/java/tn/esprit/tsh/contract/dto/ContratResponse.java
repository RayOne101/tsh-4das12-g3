package tn.esprit.tsh.contract.dto;

import tn.esprit.tsh.contract.entity.ContratBail;
import tn.esprit.tsh.contract.entity.StatutContrat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ContratResponse(
        UUID id,
        UUID logementId,
        String titreLogement,
        String adresseLogement,
        String typeLogement,
        String nomLocataire,
        String nomProprietaire,
        UUID locataireId,
        UUID proprietaireId,
        BigDecimal loyerMensuel,
        BigDecimal depotGarantie,
        LocalDate dateDebut,
        LocalDate dateFin,
        String urlPdfMinio,
        StatutContrat statut,
        Instant dateCreation
) {
    public static ContratResponse from(ContratBail c) {
        return new ContratResponse(
                c.getId(),
                c.getLogementId(),
                c.getTitreLogement(),
                c.getAdresseLogement(),
                c.getTypeLogement(),
                c.getNomLocataire(),
                c.getNomProprietaire(),
                c.getLocataireId(),
                c.getProprietaireId(),
                c.getLoyerMensuel(),
                c.getDepotGarantie(),
                c.getDateDebut(),
                c.getDateFin(),
                c.getUrlPdfMinio(),
                c.getStatut(),
                c.getDateCreation()
        );
    }
}
