package tn.esprit.tsh.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tn.esprit.tsh.contract.repository.ContratBailRepository;
import tn.esprit.tsh.contract.repository.PaiementRepository;
import tn.esprit.tsh.contract.repository.RecuPaiementRepository;
import tn.esprit.tsh.contract.service.ContractEventProducer;
import tn.esprit.tsh.contract.service.DocumentStorageService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ContractApiIntegrationTest {

    private static final UUID TENANT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID LANDLORD_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID STRANGER_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID HOUSING_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ContratBailRepository contratRepository;

    @Autowired
    private PaiementRepository paiementRepository;

    @Autowired
    private RecuPaiementRepository recuRepository;

    @MockBean
    private DocumentStorageService documentStorageService;

    @MockBean
    private ContractEventProducer eventProducer;

    @TestConfiguration
    static class JwtTestConfig {
        @Bean
        JwtDecoder jwtDecoder() {
            return token -> Jwt.withTokenValue(token)
                    .header("alg", "none")
                    .claim("scope", "test")
                    .build();
        }
    }

    @BeforeEach
    void setup() {
        recuRepository.deleteAll();
        paiementRepository.deleteAll();
        contratRepository.deleteAll();
    }

    @Test
    void contratsWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/contrats"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fullContractAndPaymentWorkflowWithIdempotentWebhook() throws Exception {
        when(documentStorageService.uploadPdf(anyString(), any(byte[].class)))
                .thenAnswer(inv -> "http://localhost:9000/tsh-contracts/" + inv.getArgument(0));
        when(documentStorageService.downloadPdf(anyString()))
                .thenReturn("%PDF-1.4 mock".getBytes());

        // 1. Creation contrat par le locataire
        String createBody = """
                {
                  "logementId": "%s",
                  "locataireId": "%s",
                  "proprietaireId": "%s",
                  "loyerMensuel": 620.000,
                  "depotGarantie": 620.000,
                  "dateDebut": "2026-09-01",
                  "dateFin": "2027-06-30"
                }
                """.formatted(HOUSING_ID, TENANT_ID, LANDLORD_ID);

        MvcResult createResult = mockMvc.perform(post("/api/contrats")
                        .with(userToken(TENANT_ID, "ROLE_USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("BROUILLON"))
                .andReturn();

        String contratId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asText();

        // Un tiers non concerne ne peut pas lire ce contrat
        mockMvc.perform(get("/api/contrats/" + contratId)
                        .with(userToken(STRANGER_ID, "ROLE_USER")))
                .andExpect(status().isForbidden());

        // 2. Generation et archivage PDF du contrat (active le contrat)
        mockMvc.perform(post("/api/contrats/" + contratId + "/generer-pdf")
                        .with(userToken(LANDLORD_ID, "ROLE_USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ACTIF"))
                .andExpect(jsonPath("$.urlPdfMinio").value("http://localhost:9000/tsh-contracts/contrats/" + contratId + "/bail.pdf"));

        // 3. Telechargement du PDF du contrat
        mockMvc.perform(get("/api/contrats/" + contratId + "/document")
                        .with(userToken(TENANT_ID, "ROLE_USER")))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));

        // 4. Initialisation d'un paiement par le locataire
        String initPaymentBody = """
                {
                  "contratId": "%s",
                  "typePaiement": "DEPOT_GARANTIE",
                  "montant": 620.000,
                  "referenceTransaction": "TX-TEST-001"
                }
                """.formatted(contratId);

        MvcResult payResult = mockMvc.perform(post("/api/paiements")
                        .with(userToken(TENANT_ID, "ROLE_USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(initPaymentBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"))
                .andReturn();

        String paiementId = objectMapper.readTree(payResult.getResponse().getContentAsString()).get("id").asText();

        // 5. Webhook avec mauvais secret -> 403
        String webhookBody = """
                {
                  "referenceTransaction": "TX-TEST-001",
                  "statut": "VALIDE"
                }
                """;

        mockMvc.perform(post("/api/paiements/webhook")
                        .header("X-Webhook-Secret", "mauvais-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookBody))
                .andExpect(status().isForbidden());

        // 6. Webhook valide -> valide le paiement et genere un recu PDF
        MvcResult webhookOk1 = mockMvc.perform(post("/api/paiements/webhook")
                        .header("X-Webhook-Secret", "test-webhook-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("VALIDE"))
                .andExpect(jsonPath("$.recu.numeroRecu").isNotEmpty())
                .andReturn();

        JsonNode recu1 = objectMapper.readTree(webhookOk1.getResponse().getContentAsString()).get("recu");

        // 7. Rejeu du meme webhook (idempotence) -> meme recu, aucun doublon cree
        MvcResult webhookOk2 = mockMvc.perform(post("/api/paiements/webhook")
                        .header("X-Webhook-Secret", "test-webhook-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("VALIDE"))
                .andReturn();

        JsonNode recu2 = objectMapper.readTree(webhookOk2.getResponse().getContentAsString()).get("recu");
        assertThat(recu2.get("id").asText()).isEqualTo(recu1.get("id").asText());
        assertThat(recuRepository.count()).isEqualTo(1);
        verify(documentStorageService, times(2)).uploadPdf(anyString(), any(byte[].class));

        // 8. Historique consultable par le proprietaire + telechargement du recu PDF
        mockMvc.perform(get("/api/paiements")
                        .with(userToken(LANDLORD_ID, "ROLE_USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(paiementId));

        mockMvc.perform(get("/api/paiements/" + paiementId + "/recu")
                        .with(userToken(TENANT_ID, "ROLE_USER")))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));
    }

    private RequestPostProcessor userToken(UUID userId, String role) {
        return jwt()
                .jwt(j -> j.subject(userId.toString())
                        .claim("realm_access", Map.of("roles", List.of(role))))
                .authorities(new SimpleGrantedAuthority(role));
    }
}
