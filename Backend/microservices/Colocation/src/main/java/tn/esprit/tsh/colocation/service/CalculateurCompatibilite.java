package tn.esprit.tsh.colocation.service;

import org.springframework.stereotype.Component;
import tn.esprit.tsh.colocation.entity.Annonce;
import tn.esprit.tsh.colocation.entity.CritereMatching;
import tn.esprit.tsh.colocation.entity.ProfilColocation;
import tn.esprit.tsh.colocation.entity.TypeAnnonce;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Calcule le score de compatibilité (0 à 100) entre un utilisateur et une annonce.
 *
 * <p>Score pondéré : budget 35, ville 25, établissement 20, préférences 20.
 * Une information inconnue rapporte 0 point : compléter son profil améliore
 * donc les suggestions.</p>
 */
@Component
public class CalculateurCompatibilite {

    /** Au-delà du budget, les points baissent jusqu'à 0 pour un dépassement de 20 %. */
    private static final double TOLERANCE_BUDGET = 0.20;

    private static final int NOMBRE_PREFERENCES = 4;

    /**
     * Calcule les points obtenus pour chaque critère.
     *
     * @param profil          le profil de l'utilisateur qui reçoit la suggestion
     * @param sesLogements    ses annonces actives PROPOSE_LOGEMENT (vide s'il cherche un logement)
     * @param annonce         l'annonce évaluée
     * @param profilAnnonceur le profil de l'annonceur, ou {@code null} s'il n'en a pas
     * @return les points par critère
     */
    public Map<CritereMatching, Integer> calculer(ProfilColocation profil, List<Annonce> sesLogements,
                                                  Annonce annonce, ProfilColocation profilAnnonceur) {
        Map<CritereMatching, Integer> points = new EnumMap<>(CritereMatching.class);
        points.put(CritereMatching.BUDGET, pointsBudget(profil, sesLogements, annonce));
        points.put(CritereMatching.VILLE, pointsVille(profil, sesLogements, annonce));
        points.put(CritereMatching.ETABLISSEMENT, profilAnnonceur != null
                && memeTexte(profil.getEtablissement(), profilAnnonceur.getEtablissement())
                ? CritereMatching.ETABLISSEMENT.getPoids() : 0);
        points.put(CritereMatching.PREFERENCES, pointsPreferences(profil, profilAnnonceur));
        return points;
    }

    private int pointsBudget(ProfilColocation profil, List<Annonce> sesLogements, Annonce annonce) {
        // L'annonce propose un logement : son loyer doit entrer dans mon budget.
        if (annonce.getTypeAnnonce() == TypeAnnonce.PROPOSE_LOGEMENT) {
            return pointsBudget(annonce.getLoyer(), profil.getBudgetMax());
        }
        // Je propose un logement : mon loyer doit entrer dans le budget de l'annonceur.
        if (!sesLogements.isEmpty()) {
            return sesLogements.stream()
                    .mapToInt(logement -> pointsBudget(logement.getLoyer(), annonce.getLoyer()))
                    .max().orElse(0);
        }
        // Nous cherchons tous les deux : nos budgets doivent être proches.
        return pointsBudget(profil.getBudgetMax().max(annonce.getLoyer()),
                profil.getBudgetMax().min(annonce.getLoyer()));
    }

    private int pointsBudget(BigDecimal loyer, BigDecimal budget) {
        int poids = CritereMatching.BUDGET.getPoids();
        if (loyer.compareTo(budget) <= 0) {
            return poids;
        }
        double depassement = loyer.subtract(budget).divide(budget, 4, RoundingMode.HALF_UP).doubleValue();
        return (int) Math.round(poids * Math.max(0, 1 - depassement / TOLERANCE_BUDGET));
    }

    private int pointsVille(ProfilColocation profil, List<Annonce> sesLogements, Annonce annonce) {
        // Un propriétaire de logement est situé là où se trouve son logement.
        boolean compatible = sesLogements.isEmpty()
                ? memeTexte(profil.getVille(), annonce.getVille())
                : sesLogements.stream().anyMatch(logement -> memeTexte(logement.getVille(), annonce.getVille()));
        return compatible ? CritereMatching.VILLE.getPoids() : 0;
    }

    private int pointsPreferences(ProfilColocation a, ProfilColocation b) {
        if (b == null) {
            return 0;
        }
        int compatibles = 0;
        if (a.getFumeur() != null && a.getFumeur().equals(b.getFumeur())) {
            compatibles++;
        }
        if (a.getAnimauxAcceptes() != null && a.getAnimauxAcceptes().equals(b.getAnimauxAcceptes())) {
            compatibles++;
        }
        if (memeChoix(a.getRythmeVie(), b.getRythmeVie())) {
            compatibles++;
        }
        if (memeChoix(a.getAmbiance(), b.getAmbiance())) {
            compatibles++;
        }
        return CritereMatching.PREFERENCES.getPoids() * compatibles / NOMBRE_PREFERENCES;
    }

    /** Deux choix sont compatibles s'ils sont identiques ou si l'un des deux est FLEXIBLE. */
    private boolean memeChoix(Enum<?> a, Enum<?> b) {
        return a != null && b != null
                && (a == b || "FLEXIBLE".equals(a.name()) || "FLEXIBLE".equals(b.name()));
    }

    /** Compare deux textes sans tenir compte des accents, de la casse ni des espaces ("Béja" = "beja "). */
    private boolean memeTexte(String a, String b) {
        return a != null && b != null && !a.isBlank() && normaliser(a).equals(normaliser(b));
    }

    private String normaliser(String texte) {
        return Normalizer.normalize(texte, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
    }
}
