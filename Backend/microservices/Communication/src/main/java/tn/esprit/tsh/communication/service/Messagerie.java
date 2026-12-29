package tn.esprit.tsh.communication.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class Messagerie {
    private final JdbcClient db;
    public Messagerie(JdbcClient db) { this.db = db; }

    public record Conversation(UUID id, UUID premier, UUID secondMembre) {}
    public record Message(UUID id, UUID conversationId, UUID auteurId, String contenu, OffsetDateTime dateEnvoi) {}
    public record Notification(UUID id, UUID messageId, UUID conversationId, boolean lue) {}

    @Transactional
    public Conversation ouvrir(UUID auteur, UUID autre) {
        if (auteur.equals(autre)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Destinataire invalide");
        var c = new Conversation(UUID.randomUUID(), auteur, autre);
        db.sql("insert into conversations(id, premier, second_membre) values (?, ?, ?)")
                .params(c.id(), auteur, autre).update();
        return c;
    }

    public List<Conversation> lister(UUID membre) {
        return db.sql("select * from conversations where premier = ? or second_membre = ? order by id")
                .params(membre, membre).query(Conversation.class).list();
    }

    private Conversation verifier(UUID membre, UUID id) {
        return db.sql("select * from conversations where id = ? and (premier = ? or second_membre = ?)")
                .params(id, membre, membre).query(Conversation.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation introuvable"));
    }

    public List<Message> historique(UUID membre, UUID id) {
        verifier(membre, id);
        return db.sql("select * from messages where conversation_id = ? order by date_envoi, id")
                .param(id).query(Message.class).list();
    }

    @Transactional
    public Message envoyer(UUID membre, UUID id, String texte) {
        Conversation c = verifier(membre, id);
        UUID destinataire = membre.equals(c.premier()) ? c.secondMembre() : c.premier();
        var msg = new Message(UUID.randomUUID(), id, membre, texte, OffsetDateTime.now());
        db.sql("insert into messages(id, conversation_id, auteur_id, contenu, date_envoi) values (?, ?, ?, ?, ?)")
                .params(msg.id(), id, membre, texte, msg.dateEnvoi()).update();
        db.sql("insert into notifications(id, message_id, destinataire_id) values (?, ?, ?)")
                .params(UUID.randomUUID(), msg.id(), destinataire).update();
        return msg;
    }

    public List<Notification> notifications(UUID membre) {
        return db.sql("""
                select n.id, n.message_id, m.conversation_id, n.lue
                from notifications n join messages m on m.id = n.message_id
                where n.destinataire_id = ? order by m.date_envoi desc, n.id
                """).param(membre).query(Notification.class).list();
    }

    public void lire(UUID membre, UUID id) {
        if (db.sql("update notifications set lue = true where id = ? and destinataire_id = ?")
                .params(id, membre).update() == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification introuvable");
        }
    }
}
