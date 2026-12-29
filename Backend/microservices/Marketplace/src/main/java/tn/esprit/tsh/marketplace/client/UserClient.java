package tn.esprit.tsh.marketplace.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import tn.esprit.tsh.marketplace.config.FeignAuthConfig;
import tn.esprit.tsh.marketplace.dto.UserProfileDto;

/**
 * Client HTTP synchrone (OpenFeign + Eureka LoadBalancer) vers le microservice User.
 */
@FeignClient(name = "User", configuration = FeignAuthConfig.class)
public interface UserClient {

    @GetMapping("/api/utilisateurs/me")
    UserProfileDto getMonProfil();
}
