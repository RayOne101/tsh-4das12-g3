package tn.esprit.tsh.colocation.entity;

/**
 * Critères du score de compatibilité et leur poids (total : 100).
 *
 * <p>Le client reçoit le nom du critère, jamais les données de l'autre
 * utilisateur (COL-06), et peut le traduire en français ou en arabe.</p>
 */
public enum CritereMatching {
    BUDGET(35),
    VILLE(25),
    ETABLISSEMENT(20),
    PREFERENCES(20);

    private final int poids;

    CritereMatching(int poids) {
        this.poids = poids;
    }

    public int getPoids() {
        return poids;
    }
}
