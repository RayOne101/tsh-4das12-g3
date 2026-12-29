package tn.esprit.tsh.marketplace.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tn.esprit.tsh.marketplace.entity.MethodePaiement;

/** Requete de paiement simule (sans Stripe) pour l'achat d'un meuble en vente. */
@Schema(description = "Requete de paiement simule (Carte bancaire Luhn, D17, Flouci ou a la livraison)")
public record PaiementRequest(

        @Schema(description = "Mode de paiement", example = "CARTE_BANCAIRE")
        @NotNull(message = "methode is required")
        MethodePaiement methode,

        @Schema(description = "Nom du titulaire (requis si CARTE_BANCAIRE)", example = "Etudiant TSH")
        @Size(max = 100)
        String titulaireCarte,

        @Schema(description = "Numero de carte (verifie par Luhn si CARTE_BANCAIRE)", example = "4242 4242 4242 4242")
        @Size(max = 25)
        String numeroCarte,

        @Schema(description = "Expiration MM/AA", example = "12/28")
        @Size(max = 7)
        String expirationCarte,

        @Schema(description = "Code CVV (3 ou 4 chiffres)", example = "123")
        @Size(max = 4)
        String cvv,

        @Schema(description = "Adresse ou gouvernorat de livraison", example = "Campus El Manar, Tunis")
        @Size(max = 250)
        String adresseLivraison
) {
}
