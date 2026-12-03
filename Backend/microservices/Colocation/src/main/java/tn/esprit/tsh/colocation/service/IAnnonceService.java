package tn.esprit.tsh.colocation.service;

import tn.esprit.tsh.colocation.dto.AnnonceRequestDTO;
import tn.esprit.tsh.colocation.dto.AnnonceResponseDTO;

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
}