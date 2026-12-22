package tn.esprit.tsh.colocation.service;

import tn.esprit.tsh.colocation.dto.ProfilColocationDTO;

import java.util.UUID;

/** Contrat de la logique métier liée au profil de colocation. */
public interface IProfilColocationService {

    /** Crée ou remplace le profil de l'utilisateur. */
    ProfilColocationDTO enregistrerProfil(ProfilColocationDTO dto, UUID utilisateurId);

    /** Retourne le profil de l'utilisateur, ou lève ResourceNotFoundException. */
    ProfilColocationDTO getProfil(UUID utilisateurId);
}
