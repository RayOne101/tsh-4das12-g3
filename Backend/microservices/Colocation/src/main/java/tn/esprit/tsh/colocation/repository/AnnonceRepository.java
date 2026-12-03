package tn.esprit.tsh.colocation.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.tsh.colocation.entity.Annonce;
import tn.esprit.tsh.colocation.entity.StatutAnnonce;

import java.util.List;
import java.util.UUID;

/**
 * Repository Spring Data JPA pour l'entité {@link Annonce}.
 *
 * <p>En étendant {@link JpaRepository}, on hérite automatiquement des opérations
 * CRUD standard (save, findById, findAll, delete, etc.) sans écrire de code.</p>
 *
 * <p>Les méthodes dérivées ci-dessous sont générées automatiquement par Spring
 * Data JPA à partir de leur nom (principe du <em>query derivation</em>).</p>
 */
public interface AnnonceRepository extends JpaRepository<Annonce, UUID> {

    /**
     * Retourne toutes les annonces ayant le statut donné.
     * Utilisé pour récupérer uniquement les annonces actives.
     *
     * @param statut le statut recherché (ex. {@code StatutAnnonce.ACTIVE})
     * @return la liste des annonces correspondantes
     */
    List<Annonce> findByStatut(StatutAnnonce statut);

    /**
     * Retourne toutes les annonces publiées par un utilisateur donné.
     *
     * @param utilisateurId l'UUID de l'utilisateur propriétaire
     * @return la liste des annonces de cet utilisateur
     */
    List<Annonce> findByUtilisateurId(UUID utilisateurId);
}