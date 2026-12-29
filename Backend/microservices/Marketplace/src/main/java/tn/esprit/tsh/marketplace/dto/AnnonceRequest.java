package tn.esprit.tsh.marketplace.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import tn.esprit.tsh.marketplace.entity.CategorieMeuble;
import tn.esprit.tsh.marketplace.entity.EtatMeuble;
import tn.esprit.tsh.marketplace.entity.TypeOffre;

import java.math.BigDecimal;

/** Champs modifiables par le vendeur. vendeurId, statut et date sont gérés par le serveur. */
@Schema(description = "Donnees de creation ou modification d'une annonce de meuble")
public record AnnonceRequest(

        @Schema(description = "Titre de l'annonce", example = "Canape 3 places velours")
        @NotBlank(message = "titre is required")
        @Size(max = 150)
        String titre,

        @Schema(description = "Description detaillee du meuble", example = "Tres bon etat, disponible pres du campus")
        @Size(max = 2000)
        String description,

        @Schema(description = "Categorie du meuble", example = "SALON")
        @NotNull(message = "categorie is required")
        CategorieMeuble categorie,

        @Schema(description = "Type d'offre", example = "VENTE")
        @NotNull(message = "typeOffre is required")
        TypeOffre typeOffre,

        @Schema(description = "Etat du meuble", example = "TRES_BON_ETAT")
        @NotNull(message = "etat is required")
        EtatMeuble etat,

        @Schema(description = "Prix en TND (force a 0 pour un DON)", example = "420")
        @NotNull(message = "prix is required")
        @PositiveOrZero(message = "prix must be positive or zero")
        BigDecimal prix,

        @Schema(description = "Gouvernorat / ville", example = "Tunis")
        @NotBlank(message = "ville is required")
        @Size(max = 100)
        String ville,

        @Schema(description = "Objet souhaite en echange (obligatoire si typeOffre = ECHANGE)", example = "Table de bureau")
        @Size(max = 250)
        String echangeContre
) {
}
