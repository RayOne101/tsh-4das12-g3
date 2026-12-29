package tn.esprit.tsh.colocation.entity;

/**
 * Enumération représentant le statut d'une demande de colocation.
 *
 * <p>Ces valeurs sont persistées en base PostgreSQL sous forme de chaîne de
 * caractères (voir {@code @Enumerated(EnumType.STRING)} dans
 * {@link DemandeColocation}), afin de conserver des valeurs lisibles et
 * robustes au renommage.</p>
 */
public enum StatutDemande {
    /** Demande créée et en attente de réponse du destinataire. */
    EN_ATTENTE,

    /** Demande acceptée par le destinataire. */
    ACCEPTEE,

    /** Demande refusée par le destinataire. */
    REFUSEE,

    /** Demande annulée par l'émetteur. */
    ANNULEE
}