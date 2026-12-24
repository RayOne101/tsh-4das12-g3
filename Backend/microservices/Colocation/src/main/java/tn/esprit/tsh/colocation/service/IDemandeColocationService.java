package tn.esprit.tsh.colocation.service;

import tn.esprit.tsh.colocation.dto.DemandeColocationRequestDTO;
import tn.esprit.tsh.colocation.dto.DemandeColocationResponseDTO;
import tn.esprit.tsh.colocation.entity.StatutDemande;

import java.util.List;
import java.util.UUID;

/**
 * Contrat de la logique métier liée aux demandes de colocation.
 */
public interface IDemandeColocationService {

    /** Crée une demande (statut EN_ATTENTE) pour l'utilisateur demandeur. */
    DemandeColocationResponseDTO creerDemande(DemandeColocationRequestDTO dto, UUID demandeurId);

    /** Retourne la demande par id (accessible au demandeur ou au cible), sinon lève ResourceNotFoundException. */
    DemandeColocationResponseDTO getDemandeParId(UUID id, UUID utilisateurId);

    /** Retourne toutes les demandes de l'utilisateur, envoyées et reçues. */
    List<DemandeColocationResponseDTO> listerMesDemandes(UUID utilisateurId);

    /** Accepte, refuse ou annule la demande selon le statut fourni. */
    DemandeColocationResponseDTO changerStatut(UUID demandeId, StatutDemande statut, UUID utilisateurId);

    /** Retourne les demandes envoyées par l'utilisateur. */
    List<DemandeColocationResponseDTO> listerDemandesEnvoyees(UUID demandeurId);

    /** Retourne les demandes reçues par l'utilisateur (cible). */
    List<DemandeColocationResponseDTO> listerDemandesRecues(UUID cibleId);

    /** Le cible accepte la demande (EN_ATTENTE -> ACCEPTEE). */
    DemandeColocationResponseDTO accepterDemande(UUID demandeId, UUID cibleId);

    /** Le cible refuse la demande (EN_ATTENTE -> REFUSEE). */
    DemandeColocationResponseDTO refuserDemande(UUID demandeId, UUID cibleId);

    /** Le demandeur annule la demande (EN_ATTENTE -> ANNULEE). */
    DemandeColocationResponseDTO annulerDemande(UUID demandeId, UUID demandeurId);
}