package tn.esprit.tsh.colocation.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Suggestion calculée : une annonce compatible avec un utilisateur.
 *
 * <p>Ces lignes sont un résultat de calcul : elles sont supprimées puis
 * recréées à chaque actualisation (COL-05).</p>
 */
@Entity
@Table(name = "suggestion", indexes = @Index(name = "idx_suggestion_utilisateur", columnList = "utilisateurId"))
@Getter
@Setter
@NoArgsConstructor
public class Suggestion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Utilisateur à qui la suggestion est destinée. */
    @Column(nullable = false)
    private UUID utilisateurId;

    /** Annonce suggérée. */
    @Column(nullable = false)
    private UUID annonceId;

    /** Score de compatibilité, de 0 à 100. */
    @Column(nullable = false)
    private int score;

    /** Noms des critères compatibles, séparés par des virgules (ex. "BUDGET,VILLE"). */
    @Column(nullable = false)
    private String criteres;

    @Column(nullable = false)
    private Instant dateCalcul;
}
