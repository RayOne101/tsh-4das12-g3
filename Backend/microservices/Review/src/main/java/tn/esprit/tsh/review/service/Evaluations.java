package tn.esprit.tsh.review.service;

import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class Evaluations {
    public enum Cible { UTILISATEUR, LOGEMENT, COLOCATION, PRESTATION, ANNONCE }
    public enum Statut { OUVERTE, EN_COURS, RESOLUE, REJETEE }
    public record Avis(UUID id, UUID auteurId, Cible typeCible, UUID cibleId, int note, String commentaire) {}
    public record Synthese(List<Avis> avis, Double moyenne) {}
    public record Reclamation(UUID id, UUID auteurId, Cible typeCible, UUID cibleId, String motif, Statut statut) {}

    private final JdbcClient db;
    public Evaluations(JdbcClient db) { this.db = db; }

    public Avis deposer(UUID auteur, Cible type, UUID cible, int note, String texte) {
        if (type == Cible.UTILISATEUR && auteur.equals(cible)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Impossible de se noter soi-même");
        }
        var avis = new Avis(UUID.randomUUID(), auteur, type, cible, note, texte);
        try {
            db.sql("insert into avis(id,auteur_id,type_cible,cible_id,note,commentaire) values (?,?,?,?,?,?)")
                    .params(avis.id(), auteur, type.name(), cible, note, texte).update();
        } catch (DuplicateKeyException duplicate) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Avis déjà déposé");
        }
        return avis;
    }

    public Synthese consulter(Cible type, UUID cible) {
        var avis = db.sql("select * from avis where type_cible = ? and cible_id = ? and visible = true order by id")
                .params(type.name(), cible).query(Avis.class).list();
        return new Synthese(avis, avis.isEmpty() ? null : avis.stream().mapToInt(Avis::note).average().orElseThrow());
    }

    public void masquer(UUID id) {
        if (db.sql("update avis set visible = false where id = ?").param(id).update() == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Avis introuvable");
        }
    }

    public Reclamation signaler(UUID auteur, Cible type, UUID cible, String motif) {
        var demande = new Reclamation(UUID.randomUUID(), auteur, type, cible, motif, Statut.OUVERTE);
        db.sql("insert into reclamations(id,auteur_id,type_cible,cible_id,motif,statut) values (?,?,?,?,?,?)")
                .params(demande.id(), auteur, type.name(), cible, motif, demande.statut().name()).update();
        return demande;
    }

    public List<Reclamation> personnelles(UUID auteur) {
        return db.sql("select * from reclamations where auteur_id = ? order by id")
                .param(auteur).query(Reclamation.class).list();
    }

    public List<Reclamation> toutes() {
        return db.sql("select * from reclamations order by id").query(Reclamation.class).list();
    }

    @Transactional
    public Reclamation traiter(UUID id, Statut statut) {
        var r = db.sql("select * from reclamations where id = ? for update")
                .param(id).query(Reclamation.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Réclamation introuvable"));
        if (r.statut() == statut) return r;
        if (statut == Statut.OUVERTE || r.statut() == Statut.RESOLUE || r.statut() == Statut.REJETEE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Changement de statut impossible");
        }
        db.sql("update reclamations set statut = ? where id = ?").params(statut.name(), id).update();
        return new Reclamation(id, r.auteurId(), r.typeCible(), r.cibleId(), r.motif(), statut);
    }
}
