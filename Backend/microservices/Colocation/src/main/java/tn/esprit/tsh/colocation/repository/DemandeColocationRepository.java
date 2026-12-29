package tn.esprit.tsh.colocation.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.tsh.colocation.entity.DemandeColocation;
import tn.esprit.tsh.colocation.entity.StatutDemande;

import java.util.List;
import java.util.UUID;

/**
 * Repository Spring Data JPA pour l'entité {@link DemandeColocation}.
 *
 * <p>En étendant {@link JpaRepository}, on hérite automatiquement des opérations
 * CRUD standard (save, findById, findAll, delete, etc.) sans écrire de code.</p>
 *
 * <p>Les méthodes dérivées ci-dessous sont générées automatiquement par Spring
 * Data JPA à partir de leur nom (principe du <em>query derivation</em>).</p>
 */
public interface DemandeColocationRepository extends JpaRepository<DemandeColocation, UUID> {

    /**
     * Retourne toutes les demandes envoyées par un utilisateur donné.
     *
     * @param demandeurId l'UUID de l'émetteur de la demande
     * @return la liste des demandes envoyées
     */
    List<DemandeColocation> findByDemandeurId(UUID demandeurId);

    /**
     * Retourne toutes les demandes reçues par un utilisateur donné.
     *
     * @param cibleId l'UUID du destinataire de la demande
     * @return la liste des demandes reçues
     */
    List<DemandeColocation> findByCibleId(UUID cibleId);

    /** Retourne les demandes dont l'utilisateur est l'émetteur ou le destinataire. */
    List<DemandeColocation> findByDemandeurIdOrCibleId(UUID demandeurId, UUID cibleId);

    /** Indique si l'annonce a déjà reçu au moins une demande, quel que soit son statut. */
    boolean existsByAnnonceId(UUID annonceId);

    /**
     * Indique si une demande EN_ATTENTE existe déjà pour un demandeur et une annonce donnés.
     *
     * @param demandeurId l'UUID de l'émetteur
     * @param annonceId   l'UUID de l'annonce concernée
     * @param statut      le statut recherché (ex. EN_ATTENTE)
     * @return true si une telle demande existe
     */
    boolean existsByDemandeurIdAndAnnonceIdAndStatut(
        UUID demandeurId,
        UUID annonceId,
        StatutDemande statut
    );
}