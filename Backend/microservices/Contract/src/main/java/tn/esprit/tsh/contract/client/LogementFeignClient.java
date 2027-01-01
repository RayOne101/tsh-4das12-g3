package tn.esprit.tsh.contract.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.tsh.contract.service.HousingClient;

import java.util.UUID;

/** Appel HTTP synchrone vers Housing : le bail a besoin du proprietaire et du loyer pour etre cree. */
@FeignClient(name = "housing", url = "${housing.url}")
public interface LogementFeignClient {

    @GetMapping("/api/logements/{id}")
    HousingClient.Logement charger(@PathVariable("id") UUID id);
}
