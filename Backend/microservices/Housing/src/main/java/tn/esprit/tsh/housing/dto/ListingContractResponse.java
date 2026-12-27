package tn.esprit.tsh.housing.dto;

import tn.esprit.tsh.housing.entity.ListingType;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Informations d'un logement nécessaires au préremplissage d'un bail
 * (microservice Contract) : contrat fonctionnel stable à huit champs.
 */
public record ListingContractResponse(
        UUID id,
        UUID proprietaireId,
        String titre,
        String adresse,
        ListingType typeLogement,
        BigDecimal loyerMensuel,
        BigDecimal depotGarantie,
        boolean disponibilite
) {
}
