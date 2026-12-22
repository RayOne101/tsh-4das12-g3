package tn.esprit.tsh.contract.service;

import tn.esprit.tsh.contract.dto.PaiementInitRequest;
import tn.esprit.tsh.contract.dto.PaiementResponse;
import tn.esprit.tsh.contract.dto.PaiementWebhookRequest;
import tn.esprit.tsh.contract.entity.StatutPaiement;

import java.util.List;
import java.util.UUID;

public interface IPaiementService {

    PaiementResponse initierPaiement(PaiementInitRequest request, UUID callerId, boolean isAdmin);

    PaiementResponse traiterWebhook(PaiementWebhookRequest request, String webhookSecretHeader);

    PaiementResponse simuler(UUID id, UUID callerId, StatutPaiement resultat);

    PaiementResponse actualiserPrestataire(UUID id, UUID callerId);

    void notifierStripe(String payload, String signature);

    void notifierKonnect(String reference);

    PaiementResponse getPaiement(UUID paiementId, UUID callerId, boolean isAdmin);

    List<PaiementResponse> listerHistoriquePaiements(UUID callerId, UUID contratId, boolean isAdmin);

    byte[] telechargerRecuPdf(UUID paiementId, UUID callerId, boolean isAdmin);
}
