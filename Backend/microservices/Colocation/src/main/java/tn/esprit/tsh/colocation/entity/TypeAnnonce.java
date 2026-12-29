package tn.esprit.tsh.colocation.entity;

/**
 * Enumération représentant le type d'une annonce de colocation.
 *
 * <p>Ces valeurs sont stockées en base PostgreSQL sous forme de chaîne de
 * caractères (voir {@code @Enumerated(EnumType.STRING)} dans {@link Annonce}),
 * ce qui garantit la lisibilité et la stabilité des données stockées.</p>
 */
public enum TypeAnnonce {
    /** Annonce publiée par une personne proposant un logement. */
    PROPOSE_LOGEMENT,

    /** Annonce publiée par une personne recherchant un logement. */
    CHERCHE_LOGEMENT
}