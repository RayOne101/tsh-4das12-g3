package tn.esprit.tsh.marketplace.service;

import tn.esprit.tsh.marketplace.dto.PaiementRequest;
import tn.esprit.tsh.marketplace.dto.PaiementResponse;

import java.util.List;
import java.util.UUID;

public interface IPaiementMeubleService {
    PaiementResponse payer(UUID annonceId, UUID acheteurId, String acheteurNom, PaiementRequest dto);
    List<PaiementResponse> listerAchats(UUID acheteurId);
    List<PaiementResponse> listerVentes(UUID vendeurId);
}
