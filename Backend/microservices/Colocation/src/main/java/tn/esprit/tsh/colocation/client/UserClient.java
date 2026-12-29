package tn.esprit.tsh.colocation.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Client HTTP synchrone vers le microservice User.
 *
 * <p>"User" est le nom inscrit dans Eureka : aucune adresse n'est écrite en dur,
 * et le load balancer choisit une instance disponible.</p>
 */
@FeignClient(name = "User", configuration = FeignAuthConfig.class)
public interface UserClient {

    @GetMapping("/api/utilisateurs/me")
    ProfilUtilisateur getMonProfil();
}
