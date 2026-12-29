package tn.esprit.tsh.transport.integration;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "User", contextId = "transportUserProfile", url = "${transport.user.url:}")
public interface UserProfileClient {

    @GetMapping("/api/utilisateurs/me")
    UserProfile currentProfile(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization);

    record UserProfile(String nom) {}
}
