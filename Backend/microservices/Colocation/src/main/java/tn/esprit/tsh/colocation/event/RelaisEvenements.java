package tn.esprit.tsh.colocation.event;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Transmet les événements une fois la transaction validée.
 *
 * <p>Une opération annulée (rollback) ne publie donc rien, et le traitement
 * asynchrone ne ralentit pas la réponse HTTP.</p>
 */
@Component
public class RelaisEvenements {

    private final DiffuseurEvenements diffuseur;

    public RelaisEvenements(DiffuseurEvenements diffuseur) {
        this.diffuseur = diffuseur;
    }

    @Async("evenementsExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void apresValidation(EvenementColocation evenement) {
        diffuseur.diffuser(evenement);
    }
}
