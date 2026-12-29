package tn.esprit.tsh.marketplace.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

/**
 * Producteur Kafka asynchrone du microservice Marketplace.
 * Publie les evenements metier sur le topic "marketplace-events" sans bloquer les requetes HTTP.
 */
@Service
public class MarketplaceEventProducer {

    private static final Logger log = LoggerFactory.getLogger(MarketplaceEventProducer.class);
    public static final String TOPIC = "marketplace-events";

    private final KafkaTemplate<String, String> kafkaTemplate;

    public MarketplaceEventProducer(@Autowired(required = false) KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publierEvenement(String typeEvenement, String annonceId, String details) {
        if (kafkaTemplate == null) {
            log.debug("KafkaTemplate absent (profil test), evenement ignore : {}:{}", typeEvenement, annonceId);
            return;
        }
        String message = typeEvenement + ":" + annonceId + ":" + details;
        try {
            kafkaTemplate.send(TOPIC, annonceId, message);
            log.info("Evenement Kafka publie sur '{}' : {}", TOPIC, message);
        } catch (Exception e) {
            log.warn("Impossible d'envoyer l'evenement Kafka (broker injoignable) : {}", e.getMessage());
        }
    }
}
