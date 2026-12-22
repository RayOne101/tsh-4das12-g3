package tn.esprit.tsh.marketplace.service;

import tn.esprit.tsh.marketplace.dto.DemandeRequest;
import tn.esprit.tsh.marketplace.dto.DemandeResponse;

import java.util.List;
import java.util.UUID;

public interface IDemandeMeubleService {
    DemandeResponse creer(UUID annonceId, UUID demandeurId, String demandeurNom, DemandeRequest dto);
    List<DemandeResponse> listerParAnnonce(UUID annonceId, UUID userId);
    List<DemandeResponse> listerEnvoyees(UUID demandeurId);
    List<DemandeResponse> listerRecues(UUID vendeurId);
    DemandeResponse accepter(UUID demandeId, UUID vendeurId);
    DemandeResponse refuser(UUID demandeId, UUID vendeurId);
    DemandeResponse annuler(UUID demandeId, UUID demandeurId);
}
