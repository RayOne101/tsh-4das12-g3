package tn.esprit.tsh.marketplace.dto;

import tn.esprit.tsh.marketplace.entity.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record AnnonceResponse(
        UUID id,
        UUID vendeurId,
        String vendeurNom,
        Boolean vendeurVerifie,
        String titre,
        String description,
        CategorieMeuble categorie,
        TypeOffre typeOffre,
        String echangeContre,
        EtatMeuble etat,
        BigDecimal prix,
        String ville,
        String photoUrl,
        StatutMeuble statut,
        LocalDateTime datePublication
) {
}
