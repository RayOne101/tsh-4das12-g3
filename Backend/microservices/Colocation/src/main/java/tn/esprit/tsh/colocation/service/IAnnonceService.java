package tn.esprit.tsh.colocation.service;

import tn.esprit.tsh.colocation.dto.AnnonceRequestDTO;
import tn.esprit.tsh.colocation.dto.AnnonceResponseDTO;
import tn.esprit.tsh.colocation.entity.StatutAnnonce;

import java.util.List;
import java.util.UUID;

/**
 * Contrat de la logique métier liée aux annonces de colocation.
 */
public interface IAnnonceService {

    /** Crée une annonce (statut ACTIVE) pour l'utilisateur fourni. */
    AnnonceResponseDTO creerAnnonce(AnnonceRequestDTO dto, UUID utilisateurId);

    /** Retourne toutes les annonces actives. */
    List<AnnonceResponseDTO> listerAnnoncesActives();

    /** Retourne l'annonce par id, ou lève ResourceNotFoundException. */
    AnnonceResponseDTO getAnnonceParId(UUID id);

    /** Retourne les annonces d'un utilisateur donné. */
    List<AnnonceResponseDTO> listerParUtilisateur(UUID utilisateurId);

    /** Modifie une annonce de l'utilisateur. Une annonce CLOTUREE ne change plus. */
    AnnonceResponseDTO modifierAnnonce(UUID id, AnnonceRequestDTO dto, UUID utilisateurId);

    /** Supprime une annonce de l'utilisateur, sauf si elle a deja recu une demande. */
    void supprimerAnnonce(UUID id, UUID utilisateurId);

    /** Change le statut d'une annonce de l'utilisateur. Une annonce CLOTUREE ne change plus. */
    AnnonceResponseDTO changerStatut(UUID id, StatutAnnonce statut, UUID utilisateurId);
}