package tn.esprit.tsh.marketplace.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tn.esprit.tsh.marketplace.entity.MethodePaiement;

/** Requete de paiement simule (sans Stripe) pour l'achat d'un meuble en vente. */
public record PaiementRequest(

        @NotNull(message = "methode is required")
        MethodePaiement methode,

        @Size(max = 100)
        String titulaireCarte,

        @Size(max = 25)
        String numeroCarte,

        @Size(max = 7)
        String expirationCarte,

        @Size(max = 4)
        String cvv,

        @Size(max = 250)
        String adresseLivraison
) {
}
