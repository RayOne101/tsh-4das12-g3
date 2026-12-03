package tn.esprit.tsh.colocation.entity;

/**
 * Enumération représentant le statut d'une annonce de colocation.
 *
 * <p>Ces valeurs sont persistées en base PostgreSQL sous forme de chaîne de
 * caractères (voir {@code @Enumerated(EnumType.STRING)} dans {@link Annonce}),
 * afin de conserver des valeurs lisibles et robustes au renommage.</p>
 */
public enum StatutAnnonce {
    /** Annonce active et visible. */
    ACTIVE,

    /** Annonce temporairement mise en pause. */
    SUSPENDUE,

    /** Annonce clôturée (plus disponible). */
    CLOTUREE
}