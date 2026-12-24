package tn.esprit.tsh.colocation.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tn.esprit.tsh.colocation.entity.Ambiance;
import tn.esprit.tsh.colocation.entity.Annonce;
import tn.esprit.tsh.colocation.entity.CritereMatching;
import tn.esprit.tsh.colocation.entity.ProfilColocation;
import tn.esprit.tsh.colocation.entity.RythmeVie;
import tn.esprit.tsh.colocation.entity.TypeAnnonce;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CalculateurCompatibiliteTest {

    private final CalculateurCompatibilite calculateur = new CalculateurCompatibilite();
    private ProfilColocation profil;
    private ProfilColocation annonceur;

    @BeforeEach
    void preparer() {
        profil = profil("Béja", "400", "ESPRIT");
        annonceur = profil("Tunis", "900", "esprit");
    }

    @Test
    void compatibiliteParfaiteDonne100() {
        assertEquals(100, total(annonce(TypeAnnonce.PROPOSE_LOGEMENT, "beja ", "400"), annonceur));
    }

    @Test
    void depassementDuBudgetReduitLesPoints() {
        assertEquals(35, budget("400"));
        assertEquals(18, budget("440"));
        assertEquals(0, budget("480"));
        assertEquals(0, budget("900"));
    }

    @Test
    void annonceurSansProfilNeCompteQueBudgetEtVille() {
        assertEquals(60, total(annonce(TypeAnnonce.PROPOSE_LOGEMENT, "Béja", "300"), null));
    }

    @Test
    void preferenceDifferenteOuInconnueRapporteZero() {
        annonceur.setFumeur(true);
        annonceur.setAmbiance(null);
        assertEquals(10, points(annonce(TypeAnnonce.PROPOSE_LOGEMENT, "Béja", "300"), List.of(), annonceur,
                CritereMatching.PREFERENCES));
    }

    @Test
    void celuiQuiProposeCompareSonLoyerAuBudgetDeLAutre() {
        List<Annonce> monLogement = List.of(annonce(TypeAnnonce.PROPOSE_LOGEMENT, "Tunis", "600"));
        assertEquals(35, points(annonce(TypeAnnonce.CHERCHE_LOGEMENT, "Tunis", "650"), monLogement, null,
                CritereMatching.BUDGET));
        assertEquals(0, points(annonce(TypeAnnonce.CHERCHE_LOGEMENT, "Tunis", "300"), monLogement, null,
                CritereMatching.BUDGET));
        assertEquals(25, points(annonce(TypeAnnonce.CHERCHE_LOGEMENT, "Tunis", "300"), monLogement, null,
                CritereMatching.VILLE));
    }

    @Test
    void deuxChercheursDoiventAvoirDesBudgetsProches() {
        assertEquals(35, points(annonce(TypeAnnonce.CHERCHE_LOGEMENT, "Béja", "400"), List.of(), null,
                CritereMatching.BUDGET));
        assertEquals(0, points(annonce(TypeAnnonce.CHERCHE_LOGEMENT, "Béja", "200"), List.of(), null,
                CritereMatching.BUDGET));
    }

    private int budget(String loyer) {
        return points(annonce(TypeAnnonce.PROPOSE_LOGEMENT, "Béja", loyer), List.of(), null, CritereMatching.BUDGET);
    }

    private int points(Annonce annonce, List<Annonce> sesLogements, ProfilColocation autre, CritereMatching critere) {
        return calculateur.calculer(profil, sesLogements, annonce, autre).get(critere);
    }

    private int total(Annonce annonce, ProfilColocation autre) {
        return calculateur.calculer(profil, List.of(), annonce, autre).values().stream()
                .mapToInt(Integer::intValue).sum();
    }

    private static ProfilColocation profil(String ville, String budget, String etablissement) {
        ProfilColocation p = new ProfilColocation();
        p.setVille(ville);
        p.setBudgetMax(new BigDecimal(budget));
        p.setEtablissement(etablissement);
        p.setFumeur(false);
        p.setAnimauxAcceptes(true);
        p.setRythmeVie(RythmeVie.FLEXIBLE);
        p.setAmbiance(Ambiance.CALME);
        return p;
    }

    private static Annonce annonce(TypeAnnonce type, String ville, String loyer) {
        Annonce a = new Annonce();
        a.setTypeAnnonce(type);
        a.setVille(ville);
        a.setLoyer(new BigDecimal(loyer));
        return a;
    }
}
