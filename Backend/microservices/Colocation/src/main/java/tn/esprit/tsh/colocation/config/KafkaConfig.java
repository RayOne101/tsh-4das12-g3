package tn.esprit.tsh.colocation.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.converter.RecordMessageConverter;
import org.springframework.kafka.support.converter.StringJsonMessageConverter;
import org.springframework.util.backoff.FixedBackOff;

/** Configuration Kafka (active si tsh.messaging.enabled=true). */
@Configuration
@ConditionalOnProperty(name = "tsh.messaging.enabled", havingValue = "true")
public class KafkaConfig {

    /** Topic des événements de colocation, à consommer aussi par MS-Communication. */
    public static final String TOPIC = "colocation.events";

    /** File d'erreurs, à partitions égales : un message garde son numéro de partition. */
    public static final String TOPIC_ERREURS = TOPIC + "-dlt";

    private static final int PARTITIONS = 3;

    @Bean
    NewTopic colocationTopic() {
        return TopicBuilder.name(TOPIC).partitions(PARTITIONS).replicas(1).build();
    }

    @Bean
    NewTopic colocationErreursTopic() {
        return TopicBuilder.name(TOPIC_ERREURS).partitions(PARTITIONS).replicas(1).build();
    }

    /** Convertit le JSON reçu vers le type du paramètre du @KafkaListener. */
    @Bean
    RecordMessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new StringJsonMessageConverter(objectMapper);
    }

    /** Deux nouvelles tentatives à une seconde d'intervalle, puis envoi dans la file d'erreurs. */
    @Bean
    CommonErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        DeadLetterPublishingRecoverer versFileErreurs = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (message, erreur) -> new TopicPartition(TOPIC_ERREURS, message.partition()));
        return new DefaultErrorHandler(versFileErreurs, new FixedBackOff(1000L, 2));
    }
}
