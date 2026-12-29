package tn.esprit.tsh.transport;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;
import tn.esprit.tsh.transport.integration.UserProfileClient;

@SpringBootApplication
@EnableFeignClients(clients = UserProfileClient.class)
@EnableScheduling
public class TransportApplication {
    public static void main(String[] args) {
        SpringApplication.run(TransportApplication.class, args);
    }
}
