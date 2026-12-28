package tn.esprit.tsh.contract.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.contract.exception.ResourceNotFoundException;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class HousingClient {
    public record Logement(UUID id, UUID proprietaireId, String titre, String adresse, String typeLogement,
                           BigDecimal loyerMensuel, BigDecimal depotGarantie, boolean disponibilite) {}

    private final RestClient client;

    public HousingClient(RestClient.Builder builder, @Value("${housing.url}") String url) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(5000);
        client = builder.baseUrl(url).requestFactory(factory).build();
    }

    public Logement charger(UUID id) {
        Logement bien;
        try {
            bien = client.get().uri("/api/logements/{id}", id).retrieve().body(Logement.class);
        } catch (RestClientException ex) {
            if (ex instanceof RestClientResponseException http && http.getStatusCode().value() == 404) {
                throw new ResourceNotFoundException("Logement", id);
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Le service Logement est indisponible. Réessaie dans un instant.", ex);
        }
        if (bien == null || !id.equals(bien.id()) || bien.proprietaireId() == null
                || bien.titre() == null || bien.titre().isBlank() || bien.adresse() == null || bien.adresse().isBlank()
                || bien.typeLogement() == null || bien.loyerMensuel() == null || bien.loyerMensuel().signum() < 0
                || (bien.depotGarantie() != null && bien.depotGarantie().signum() < 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Les données du logement sont incomplètes.");
        }
        return bien;
    }
}
