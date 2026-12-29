package tn.esprit.tsh.marketplace.mapper;

import tn.esprit.tsh.marketplace.dto.DemandeResponse;
import tn.esprit.tsh.marketplace.entity.AnnonceMeuble;
import tn.esprit.tsh.marketplace.entity.DemandeMeuble;

public final class DemandeMapper {

    private DemandeMapper() {
    }

    public static DemandeResponse toResponse(DemandeMeuble d) {
        if (d == null) {
            return null;
        }
        AnnonceMeuble a = d.getAnnonce();
        return new DemandeResponse(
                d.getId(),
                a.getId(),
                a.getTitre(),
                a.getPhotoUrl(),
                a.getVendeurId(),
                a.getVendeurNom(),
                d.getDemandeurId(),
                d.getDemandeurNom(),
                d.getPrixPropose(),
                d.getMessage(),
                d.getStatut(),
                d.getDateCreation());
    }
}
