package tn.esprit.tsh.colocation.event;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tn.esprit.tsh.colocation.config.KafkaConfig;

/** Consomme les événements de colocation pour actualiser les suggestions (COL-05). */
@Component
@ConditionalOnProperty(name = "tsh.messaging.enabled", havingValue = "true")
public class ConsommateurKafka {

    private final ActualisationSuggestions actualisation;

    public ConsommateurKafka(ActualisationSuggestions actualisation) {
        this.actualisation = actualisation;
    }

    @KafkaListener(topics = KafkaConfig.TOPIC, groupId = "colocation-suggestions")
    public void recevoir(EvenementColocation evenement) {
        actualisation.traiter(evenement);
    }
}
