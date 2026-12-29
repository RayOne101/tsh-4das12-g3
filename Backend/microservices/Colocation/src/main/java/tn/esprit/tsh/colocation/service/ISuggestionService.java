package tn.esprit.tsh.colocation.service;

import tn.esprit.tsh.colocation.dto.SuggestionResponseDTO;

import java.util.List;
import java.util.UUID;

/** Contrat du matching : consultation (COL-04) et actualisation (COL-05) des suggestions. */
public interface ISuggestionService {

    /** Suggestions de l'utilisateur, triées par score décroissant. Exige un profil de colocation. */
    List<SuggestionResponseDTO> listerSuggestions(UUID utilisateurId);

    /** Recalcule les suggestions d'un utilisateur (sans effet s'il n'a pas de profil). */
    void actualiserPour(UUID utilisateurId);

    /** Recalcule les suggestions de tous les utilisateurs ayant un profil. */
    void actualiserTous();
}
