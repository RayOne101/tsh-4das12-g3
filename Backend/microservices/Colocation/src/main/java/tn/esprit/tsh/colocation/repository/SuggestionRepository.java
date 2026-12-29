package tn.esprit.tsh.colocation.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.tsh.colocation.entity.Suggestion;

import java.util.List;
import java.util.UUID;

/** Repository Spring Data JPA pour l'entité {@link Suggestion}. */
public interface SuggestionRepository extends JpaRepository<Suggestion, UUID> {

    /** Suggestions d'un utilisateur, de la plus compatible à la moins compatible. */
    List<Suggestion> findByUtilisateurIdOrderByScoreDesc(UUID utilisateurId);

    /** Supprime en une seule requête les suggestions d'un utilisateur avant un recalcul. */
    @Modifying
    @Query("delete from Suggestion s where s.utilisateurId = :utilisateurId")
    void supprimerPourUtilisateur(@Param("utilisateurId") UUID utilisateurId);
}
