package tn.esprit.tsh.marketplace.repository;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import tn.esprit.tsh.marketplace.entity.AnnonceMeuble;
import tn.esprit.tsh.marketplace.entity.CategorieMeuble;
import tn.esprit.tsh.marketplace.entity.EtatMeuble;
import tn.esprit.tsh.marketplace.entity.StatutMeuble;
import tn.esprit.tsh.marketplace.entity.TypeOffre;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Criteres dynamiques pour la recherche et le filtrage des annonces actives. */
public final class AnnonceSpecification {

    private AnnonceSpecification() {
    }

    public static Specification<AnnonceMeuble> activesAvecFiltres(
            String q,
            CategorieMeuble categorie,
            TypeOffre typeOffre,
            EtatMeuble etat,
            String ville,
            BigDecimal prixMax) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("statut"), StatutMeuble.ACTIVE));

            if (categorie != null) {
                predicates.add(cb.equal(root.get("categorie"), categorie));
            }
            if (typeOffre != null) {
                predicates.add(cb.equal(root.get("typeOffre"), typeOffre));
            }
            if (etat != null) {
                predicates.add(cb.equal(root.get("etat"), etat));
            }
            if (ville != null && !ville.isBlank()) {
                String pattern = "%" + ville.trim().toLowerCase() + "%";
                predicates.add(cb.like(cb.lower(root.get("ville")), pattern));
            }
            if (prixMax != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("prix"), prixMax));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("titre")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern),
                        cb.like(cb.lower(root.get("ville")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("echangeContre"), "")), pattern)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
