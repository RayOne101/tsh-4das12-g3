package tn.esprit.tsh.colocation.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tn.esprit.tsh.colocation.config.KafkaConfig;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Publie les événements en JSON sur Kafka. */
@Slf4j
@Component
@ConditionalOnProperty(name = "tsh.messaging.enabled", havingValue = "true")
public class DiffuseurKafka implements DiffuseurEvenements {

    private static final int DELAI_ENVOI_SECONDES = 15;

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final ActualisationSuggestions actualisation;

    public DiffuseurKafka(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper,
                          ActualisationSuggestions actualisation) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.actualisation = actualisation;
    }

    @Override
    public void diffuser(EvenementColocation evenement) {
        try {
            // Même clé = même partition : les événements d'une annonce restent dans l'ordre.
            String cle = String.valueOf(
                    evenement.annonceId() != null ? evenement.annonceId() : evenement.acteurId());
            kafkaTemplate.send(KafkaConfig.TOPIC, cle, objectMapper.writeValueAsString(evenement))
                    .get(DELAI_ENVOI_SECONDES, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (JsonProcessingException | KafkaException | ExecutionException | TimeoutException e) {
            // Kafka indisponible : les suggestions restent à jour, mais la notification est perdue.
            log.error("Evenement {} non publie sur Kafka", evenement, e);
            actualisation.traiter(evenement);
        }
    }
}
