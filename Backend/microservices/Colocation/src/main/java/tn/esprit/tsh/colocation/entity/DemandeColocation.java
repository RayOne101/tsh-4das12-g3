package tn.esprit.tsh.colocation.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Entité JPA représentant une demande de colocation.
 *
 * <p>Cette classe est mappée sur la table PostgreSQL {@code demande_colocation}
 * (base {@code tsh_colocation}).</p>
 *
 * <p>Les champs {@link #demandeurId} et {@link #cibleId} conservent uniquement
 * l'UUID des utilisateurs (respectivement l'émetteur et le destinataire) : ce
 * sont des références simples, sans relation JPA {@code @ManyToOne}, car les
 * utilisateurs vivent dans le microservice User (principe
 * Database-per-Service).</p>
 */
@Entity
@Table(name = "demande_colocation")
@Getter
@Setter
@NoArgsConstructor
public class DemandeColocation {

    /**
     * Identifiant unique de la demande (clé primaire).
     * Généré automatiquement par Hibernate sous forme d'UUID.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /**
     * Statut de la demande.
     * {@code @Enumerated(EnumType.STRING)} impose le stockage du nom de la
     * valeur (ex. "EN_ATTENTE") plutôt que son index numérique.
     */
    @Enumerated(EnumType.STRING)
    private StatutDemande statut;

    /**
     * UUID de l'utilisateur qui envoie la demande.
     * Référence simple vers le microservice User, sans relation JPA.
     */
    @Column(nullable = false)
    private UUID demandeurId;

    /**
     * Nom du demandeur, lu dans le microservice User à la création.
     * {@code null} si ce microservice était indisponible.
     */
    private String demandeurNom;

    /**
     * UUID de l'utilisateur destinataire de la demande.
     * Référence simple vers le microservice User, sans relation JPA.
     */
    @Column(nullable = false)
    private UUID cibleId;

    /**
     * UUID de l'annonce concernée par la demande.
     * Référence simple (pas de relation JPA), l'annonce vit dans ce microservice
     * mais on conserve l'UUID par cohérence avec le principe Database-per-Service.
     */
    @Column(nullable = false)
    private UUID annonceId;

    /**
     * Message libre accompagnant la demande.
     */
    @Column(columnDefinition = "TEXT")
    private String message;
}