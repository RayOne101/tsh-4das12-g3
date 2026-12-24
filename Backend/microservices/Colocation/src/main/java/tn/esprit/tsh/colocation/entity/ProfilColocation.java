package tn.esprit.tsh.colocation.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Critères de colocation d'un utilisateur, utilisés par le matching (COL-04).
 *
 * <p>Un utilisateur possède au plus un profil : son UUID (issu du JWT) sert
 * directement de clé primaire. Les préférences sont facultatives.</p>
 */
@Entity
@Table(name = "profil_colocation")
@Getter
@Setter
@NoArgsConstructor
public class ProfilColocation {

    /** UUID de l'utilisateur (référence vers le microservice User). */
    @Id
    private UUID utilisateurId;

    /** Ville recherchée. */
    @Column(nullable = false)
    private String ville;

    /** Loyer mensuel maximal, en DT. */
    @Column(nullable = false)
    private BigDecimal budgetMax;

    /** Établissement d'enseignement (facultatif). */
    private String etablissement;

    /** L'utilisateur est-il fumeur ? (facultatif) */
    private Boolean fumeur;

    /** L'utilisateur accepte-t-il les animaux ? (facultatif) */
    private Boolean animauxAcceptes;

    @Enumerated(EnumType.STRING)
    private RythmeVie rythmeVie;

    @Enumerated(EnumType.STRING)
    private Ambiance ambiance;
}
