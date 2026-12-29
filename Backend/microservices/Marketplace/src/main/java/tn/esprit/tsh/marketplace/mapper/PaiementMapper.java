package tn.esprit.tsh.marketplace.mapper;

import tn.esprit.tsh.marketplace.dto.PaiementResponse;
import tn.esprit.tsh.marketplace.entity.AnnonceMeuble;
import tn.esprit.tsh.marketplace.entity.PaiementMeuble;

public final class PaiementMapper {

    private PaiementMapper() {
    }

    public static PaiementResponse toResponse(PaiementMeuble p) {
        if (p == null) {
            return null;
        }
        AnnonceMeuble a = p.getAnnonce();
        return new PaiementResponse(
                p.getId(),
                a.getId(),
                a.getTitre(),
                a.getPhotoUrl(),
                a.getVendeurId(),
                a.getVendeurNom(),
                p.getAcheteurId(),
                p.getAcheteurNom(),
                p.getMontant(),
                p.getMethode(),
                p.getReferenceTransaction(),
                p.getCarteMasquee(),
                p.getAdresseLivraison(),
                p.getStatut(),
                p.getDatePaiement());
    }
}
