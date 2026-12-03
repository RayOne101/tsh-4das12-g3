package tn.esprit.tsh.contract.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Publie les evenements metier des contrats et paiements vers Kafka (tsh.contracts.events).
 */
@Service
public class ContractEventProducer {

    private static final Logger log = LoggerFactory.getLogger(ContractEventProducer.class);
    public static final String TOPIC = "tsh.contracts.events";

    private final KafkaTemplate<String, String> kafkaTemplate;

    public ContractEventProducer(ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider) {
        this.kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
    }

    public void publierEvenement(String typeEvenement, UUID aggregateId, UUID destinataireId) {
        if (kafkaTemplate == null) {
            log.debug("Kafka desactive, evenement '{}' ignore pour {}", typeEvenement, aggregateId);
            return;
        }
        String key = aggregateId.toString();
        String payload = typeEvenement + ":" + aggregateId + ":" + destinataireId;
        try {
            kafkaTemplate.send(TOPIC, key, payload);
            log.info("Evenement Kafka publie sur '{}' : {}", TOPIC, payload);
        } catch (Exception e) {
            log.warn("Impossible d'envoyer l'evenement Kafka : {}", e.getMessage());
        }
    }
}
