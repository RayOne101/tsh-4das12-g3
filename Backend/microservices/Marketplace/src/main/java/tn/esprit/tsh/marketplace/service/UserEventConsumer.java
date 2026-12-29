package tn.esprit.tsh.marketplace.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Consommateur Kafka asynchrone : ecoute le topic "user-events" publie par le microservice User.
 */
@Service
public class UserEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(UserEventConsumer.class);
    private static final int MAX_HISTORY = 50;

    private final List<String> evenementsRecus = new CopyOnWriteArrayList<>();

    @KafkaListener(topics = "user-events", groupId = "${spring.kafka.consumer.group-id:marketplace-service-group}")
    public void onUserEvent(String message) {
        String entree = LocalDateTime.now() + " | " + message;
        evenementsRecus.add(0, entree);
        while (evenementsRecus.size() > MAX_HISTORY) {
            evenementsRecus.remove(evenementsRecus.size() - 1);
        }
        log.info("Evenement Kafka recu depuis User (topic 'user-events') : {}", message);
    }

    public List<String> getDerniersEvenements() {
        return List.copyOf(evenementsRecus);
    }
}
