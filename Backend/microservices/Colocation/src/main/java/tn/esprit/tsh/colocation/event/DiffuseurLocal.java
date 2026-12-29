package tn.esprit.tsh.colocation.event;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Sans Kafka (tsh.messaging.enabled=false) : les suggestions sont actualisées directement. */
@Component
@ConditionalOnProperty(name = "tsh.messaging.enabled", havingValue = "false")
public class DiffuseurLocal implements DiffuseurEvenements {

    private final ActualisationSuggestions actualisation;

    public DiffuseurLocal(ActualisationSuggestions actualisation) {
        this.actualisation = actualisation;
    }

    @Override
    public void diffuser(EvenementColocation evenement) {
        actualisation.traiter(evenement);
    }
}
