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

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Entité JPA représentant une annonce de colocation.
 *
 * <p>Cette classe est mappée sur la table PostgreSQL {@code annonce}.</p>
 *
 * <p>Le champ {@link #utilisateurId} conserve uniquement l'UUID de
 * l'utilisateur provenant du microservice User : il s'agit d'une référence
 * simple (pas de relation JPA {@code @ManyToOne}) car l'utilisateur vit dans
 * un autre microservice.</p>
 */
@Entity
@Table(name = "annonce")
@Getter
@Setter
@NoArgsConstructor
public class Annonce {

    /**
     * Identifiant unique de l'annonce (clé primaire).
     * Généré automatiquement par Hibernate sous forme d'UUID.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Titre de l'annonce. */
    private String titre;

    /** Ville du logement concerné par l'annonce. */
    private String ville;

    /**
     * Loyer de l'annonce.
     * {@link BigDecimal} est utilisé pour garantir la précision des montants
     * monétaires (évite les erreurs d'arrondi de float/double).
     */
    private BigDecimal loyer;

    /**
     * Statut de l'annonce.
     * {@code @Enumerated(EnumType.STRING)} impose le stockage du nom de la
     * valeur (ex. "ACTIVE") plutôt que son index numérique.
     */
    @Enumerated(EnumType.STRING)
    private StatutAnnonce statut;

    /** Indique si le logement est meublé. */
    private Boolean meuble;

    /**
     * Type de l'annonce (propose ou cherche un logement).
     * Stocké en base sous forme de chaîne via {@code EnumType.STRING}.
     */
    @Enumerated(EnumType.STRING)
    private TypeAnnonce typeAnnonce;

    /**
     * UUID de l'utilisateur propriétaire de l'annonce.
     * Référence simple vers le microservice User, sans relation JPA.
     */
    @Column(nullable = false)
    private UUID utilisateurId;
}