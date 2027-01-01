package tn.esprit.tsh.contract.service;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.contract.client.LogementFeignClient;
import tn.esprit.tsh.contract.exception.ResourceNotFoundException;

import java.math.BigDecimal;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class HousingClient {
    public record Logement(UUID id, UUID proprietaireId, String titre, String adresse, String typeLogement,
                           BigDecimal loyerMensuel, BigDecimal depotGarantie, boolean disponibilite) {}

    private final LogementFeignClient client;

    public Logement charger(UUID id) {
        Logement bien;
        try {
            bien = client.charger(id);
        } catch (FeignException.NotFound ex) {
            throw new ResourceNotFoundException("Logement", id);
        } catch (FeignException ex) {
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
