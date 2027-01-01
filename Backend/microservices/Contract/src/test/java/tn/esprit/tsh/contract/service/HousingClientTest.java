package tn.esprit.tsh.contract.service;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.contract.client.LogementFeignClient;
import tn.esprit.tsh.contract.exception.ResourceNotFoundException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Verifie le vrai client OpenFeign contre un serveur HTTP local. */
@SpringBootTest(classes = HousingClient.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "spring.cloud.openfeign.client.config.housing.read-timeout=300")
@ImportAutoConfiguration({FeignAutoConfiguration.class, HttpMessageConvertersAutoConfiguration.class,
        JacksonAutoConfiguration.class})
@EnableFeignClients(clients = LogementFeignClient.class)
class HousingClientTest {

    private static final UUID ID = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final HttpServer SERVEUR = demarrer();
    private static volatile int statut;
    private static volatile String corps;
    private static volatile long delai;
    private static volatile String requete;

    @Autowired
    private HousingClient housing;

    private static HttpServer demarrer() {
        try {
            HttpServer serveur = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            serveur.setExecutor(Executors.newCachedThreadPool(tache -> {
                Thread thread = new Thread(tache);
                thread.setDaemon(true);
                return thread;
            }));
            serveur.createContext("/", echange -> {
                requete = echange.getRequestMethod() + " " + echange.getRequestURI();
                try {
                    Thread.sleep(delai);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                byte[] octets = corps.getBytes(StandardCharsets.UTF_8);
                echange.getResponseHeaders().add("Content-Type", "application/json");
                echange.sendResponseHeaders(statut, octets.length);
                echange.getResponseBody().write(octets);
                echange.close();
            });
            serveur.start();
            return serveur;
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @DynamicPropertySource
    static void adresse(DynamicPropertyRegistry registre) {
        registre.add("housing.url", () -> "http://localhost:" + SERVEUR.getAddress().getPort());
    }

    @AfterAll
    static void arreter() {
        SERVEUR.stop(0);
    }

    @BeforeEach
    void reponseValide() {
        statut = 200;
        delai = 0;
        corps = """
                {"id":"%s","proprietaireId":"22222222-2222-2222-2222-222222222222","titre":"Studio",
                 "adresse":"Tunis","typeLogement":"STUDIO","loyerMensuel":450.125,"depotGarantie":450,
                 "disponibilite":true,"champInconnu":"ignore"}
                """.formatted(ID);
    }

    @Test
    void litLeLogement() {
        var bien = housing.charger(ID);
        assertThat(requete).isEqualTo("GET /api/logements/" + ID);
        assertThat(bien.loyerMensuel()).isEqualByComparingTo("450.125");
        assertThat(bien.disponibilite()).isTrue();
    }

    @Test
    void logementIntrouvable() {
        statut = 404;
        assertThatThrownBy(() -> housing.charger(ID)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void serviceEnErreurOuTropLent() {
        statut = 500;
        verifierStatut(503);
        statut = 200;
        delai = 900;
        verifierStatut(503);
    }

    @Test
    void reponseIllisibleOuIncomplete() {
        corps = "pas du json";
        verifierStatut(503);
        corps = "{\"id\":\"" + ID + "\"}";
        verifierStatut(502);
    }

    private void verifierStatut(int attendu) {
        assertThatThrownBy(() -> housing.charger(ID)).isInstanceOfSatisfying(ResponseStatusException.class,
                ex -> assertThat(ex.getStatusCode().value()).isEqualTo(attendu));
    }
}
