package tn.esprit.tsh.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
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
import tn.esprit.tsh.contract.entity.StatutContrat;
import tn.esprit.tsh.contract.entity.StatutPaiement;
import tn.esprit.tsh.contract.entity.TypePaiement;
import tn.esprit.tsh.contract.dto.PaiementInitRequest;
import tn.esprit.tsh.contract.dto.PaiementWebhookRequest;
import tn.esprit.tsh.contract.dto.ContratCreateRequest;
import tn.esprit.tsh.contract.service.IContratService;
import tn.esprit.tsh.contract.service.IPaiementService;
import tn.esprit.tsh.contract.exception.ConflictException;
import tn.esprit.tsh.contract.repository.PaiementRepository;
import tn.esprit.tsh.contract.repository.RecuPaiementRepository;
import tn.esprit.tsh.contract.service.ContractEventProducer;
import tn.esprit.tsh.contract.service.DocumentStorageService;
import tn.esprit.tsh.contract.service.HousingClient;
import tn.esprit.tsh.contract.service.ProfilClient;

import java.util.List;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

    private static final LocalDate DEBUT = LocalDate.now().plusMonths(1);
    private static final LocalDate FIN = DEBUT.plusMonths(9);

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

    @Autowired
    private IContratService contrats;

    @Autowired
    private IPaiementService paiements;

    @MockBean
    private DocumentStorageService documentStorageService;

    @MockBean
    private ContractEventProducer eventProducer;

    @MockBean
    private HousingClient housing;

    @MockBean
    private ProfilClient profils;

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
        when(profils.courant(TENANT_ID)).thenReturn(new ProfilClient.Profil("Lina Test", "20000000"));
        when(profils.courant(STRANGER_ID)).thenReturn(new ProfilClient.Profil("Sami Test", null));
        when(profils.courant(LANDLORD_ID)).thenReturn(new ProfilClient.Profil("Ali Test", null));
        recuRepository.deleteAll();
        paiementRepository.deleteAll();
        contratRepository.deleteAll();
        when(housing.charger(HOUSING_ID)).thenReturn(new HousingClient.Logement(HOUSING_ID, LANDLORD_ID,
                "Studio calme", "Rue des Jasmins, Ariana", "STUDIO", new BigDecimal("620.125"), new BigDecimal("500"), true));
    }

    @Test
    void contratsWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/contrats"))
                .andExpect(status().isUnauthorized());
    }

    private UUID creerBail() {
        return creerBail(TENANT_ID);
    }

    private UUID creerBail(UUID locataire) {
        var demande = new ContratCreateRequest(HOUSING_ID, locataire, LANDLORD_ID,
                new BigDecimal("620.125"), new BigDecimal("500.000"),
                DEBUT, FIN);
        return contrats.creerContrat(demande, locataire, false).id();
    }

    @Test
    void swaggerProposeLeJetonKeycloak() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.security[0].bearerAuth").exists());
    }

    @Test
    void bailDepuisAnnonceSansSaisieManuelle() throws Exception {
        var body = """
                {"logementId":"%s","dateDebut":"%s","dateFin":"%s"}
                """.formatted(HOUSING_ID, DEBUT, FIN);
        var creation = mockMvc.perform(post("/api/contrats").with(userToken(TENANT_ID, "ROLE_USER"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.locataireId").value(TENANT_ID.toString()))
                .andExpect(jsonPath("$.proprietaireId").value(LANDLORD_ID.toString()))
                .andExpect(jsonPath("$.adresseLogement").value("Rue des Jasmins, Ariana"))
                .andExpect(jsonPath("$.loyerMensuel").value(620.125))
                .andExpect(jsonPath("$.depotGarantie").value(500))
                .andReturn();
        String id = objectMapper.readTree(creation.getResponse().getContentAsString()).get("id").asText();
        mockMvc.perform(get("/api/contrats").with(userToken(LANDLORD_ID, "ROLE_USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].statut").value("BROUILLON"));
        mockMvc.perform(get("/api/contrats").with(userToken(STRANGER_ID, "ROLE_USER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(post("/api/contrats/{id}/generer-pdf", id).with(userToken(TENANT_ID, "ROLE_USER")))
                .andExpect(status().isForbidden());
        when(documentStorageService.uploadPdf(anyString(), any(byte[].class))).thenReturn("bail.pdf");
        mockMvc.perform(post("/api/contrats/{id}/generer-pdf", id).with(userToken(LANDLORD_ID, "ROLE_USER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("ACTIF"));
        mockMvc.perform(post("/api/contrats").with(userToken(LANDLORD_ID, "ROLE_USER"))
                        .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        for (String champ : List.of("\"proprietaireId\":\"" + STRANGER_ID + "\"", "\"loyerMensuel\":1", "\"depotGarantie\":0")) {
            mockMvc.perform(post("/api/contrats").with(userToken(TENANT_ID, "ROLE_USER"))
                            .contentType(MediaType.APPLICATION_JSON).content(body.replace("}", "," + champ + "}")))
                    .andExpect(status().isConflict());
        }
        when(housing.charger(HOUSING_ID)).thenReturn(new HousingClient.Logement(HOUSING_ID, LANDLORD_ID,
                "Studio", "Ariana", "STUDIO", BigDecimal.TEN, null, false));
        mockMvc.perform(post("/api/contrats").with(userToken(TENANT_ID, "ROLE_USER"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict());
        assertThat(contratRepository.count()).isEqualTo(1);
    }

    private org.springframework.test.web.servlet.ResultActions demander(Object debut, Object fin) throws Exception {
        return mockMvc.perform(post("/api/contrats").with(userToken(TENANT_ID, "ROLE_USER"))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"logementId":"%s","dateDebut":"%s","dateFin":"%s"}
                        """.formatted(HOUSING_ID, debut, fin)));
    }

    @Test
    void datesInvalidesSignaleesParChamp() throws Exception {
        var hier = LocalDate.now().minusDays(2);
        demander(hier, FIN).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.dateDebut").exists());
        for (var fin : List.of(DEBUT, DEBUT.minusDays(1), DEBUT.plusMonths(1).minusDays(2), DEBUT.plusYears(5).plusDays(1))) {
            demander(DEBUT, fin).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.dateFin").exists());
        }
        demander("2027-02-30", FIN).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.dateDebut").value("Date invalide (format attendu : AAAA-MM-JJ)"));
        demander(DEBUT, "20270-01-01").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.dateFin").exists());
        assertThat(contratRepository.count()).isZero();
    }

    @Test
    void dureesLimitesAcceptees() throws Exception {
        demander(DEBUT, DEBUT.plusMonths(1).minusDays(1)).andExpect(status().isCreated());
        contratRepository.deleteAll();
        demander(DEBUT, DEBUT.plusYears(5)).andExpect(status().isCreated());
    }

    @Test
    void demandeEnDoubleRefusee() throws Exception {
        var id = creerBail();
        demander(DEBUT, FIN).andExpect(status().isConflict());
        demander(FIN, FIN.plusMonths(3)).andExpect(status().isConflict());
        demander(FIN.plusDays(1), FIN.plusMonths(3)).andExpect(status().isCreated());
        // Une demande retirée libère la période, et un autre locataire garde le droit de postuler.
        contrats.terminer(id, TENANT_ID, false);
        demander(DEBUT, FIN).andExpect(status().isCreated());
        creerBail(STRANGER_ID);
    }

    @Test
    void demandeExpireeNonApprouvable() {
        var id = creerBail();
        var bail = contratRepository.findById(id).orElseThrow();
        bail.setDateDebut(LocalDate.now().minusMonths(6));
        bail.setDateFin(LocalDate.now().minusDays(2));
        contratRepository.save(bail);
        assertThatThrownBy(() -> contrats.genererEtArchiverPdf(id, LANDLORD_ID, false)).isInstanceOf(ConflictException.class);
    }

    @Test
    void accordProprietaireEtFinDuBail() throws Exception {
        var id = creerBail();
        var route = "/api/contrats/" + id;
        var demande = new PaiementInitRequest(id, TypePaiement.LOYER, new BigDecimal("620.125"), null);
        assertThatThrownBy(() -> paiements.initierPaiement(demande, TENANT_ID, false))
                .isInstanceOf(ConflictException.class);
        mockMvc.perform(post(route + "/generer-pdf").with(userToken(TENANT_ID, "ROLE_USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(route + "/resilier").with(userToken(STRANGER_ID, "ROLE_USER")))
                .andExpect(status().isForbidden());
        when(documentStorageService.uploadPdf(anyString(), any(byte[].class))).thenReturn("bail.pdf");
        contrats.genererEtArchiverPdf(id, LANDLORD_ID, false);
        contrats.genererEtArchiverPdf(id, LANDLORD_ID, false);
        verify(documentStorageService).uploadPdf(anyString(), any(byte[].class));
        mockMvc.perform(post(route + "/resilier").with(userToken(TENANT_ID, "ROLE_USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(route + "/resilier").with(userToken(LANDLORD_ID, "ROLE_USER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("RESILIE"));
        assertThatThrownBy(() -> paiements.initierPaiement(demande, TENANT_ID, false))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void clotureUniquementApresFin() {
        var id = creerBail();
        var bail = contratRepository.findById(id).orElseThrow();
        bail.setStatut(StatutContrat.ACTIF);
        bail.setDateFin(LocalDate.now().plusDays(30));
        contratRepository.save(bail);
        assertThatThrownBy(() -> contrats.terminer(id, LANDLORD_ID, true)).isInstanceOf(ConflictException.class);
        bail.setDateDebut(LocalDate.now().minusMonths(6));
        bail.setDateFin(LocalDate.now().minusDays(1));
        contratRepository.save(bail);
        assertThat(contrats.terminer(id, LANDLORD_ID, true).statut()).isEqualTo(StatutContrat.CLOTURE);
    }

    @Test
    void deuxApprobationsConcurrentesUnSeulBailActif() {
        var premier = creerBail();
        var second = creerBail(STRANGER_ID);
        when(documentStorageService.uploadPdf(anyString(), any(byte[].class))).thenReturn("bail.pdf");
        var autre = CompletableFuture.supplyAsync(() -> approuverSiLibre(premier));
        assertThat(approuverSiLibre(second)).isNotEqualTo(autre.join());
        verify(documentStorageService).uploadPdf(anyString(), any(byte[].class));
    }

    private boolean approuverSiLibre(UUID id) {
        try {
            contrats.genererEtArchiverPdf(id, LANDLORD_ID, false);
            return true;
        } catch (ConflictException ex) {
            return false;
        }
    }

    @Test
    void premierPdfActifEtEchecStockageConserveLeBrouillon() {
        UUID id = creerBail();
        when(documentStorageService.uploadPdf(anyString(), any(byte[].class)))
                .thenThrow(new IllegalStateException("MinIO indisponible"))
                .thenAnswer(invocation -> {
                    byte[] document = invocation.getArgument(1);
                    try (var pdf = Loader.loadPDF(document)) {
                        var form = pdf.getDocumentCatalog().getAcroForm();
                        assertThat(form.getField("locataireNom").getValueAsString()).isEqualTo("Lina Test");
                        assertThat(form.getField("locataireTelephone").getValueAsString()).isEqualTo("20000000");
                        assertThat(form.getField("bailleurNom").getValueAsString()).isEqualTo("Ali Test");
                        assertThat(form.getField("adresseLogement").getValueAsString()).isEqualTo("Rue des Jasmins, Ariana");
                        assertThat(form.getField("description").getValueAsString()).isEqualTo("Studio - Studio calme");
                        assertThat(new PDFTextStripper().getText(pdf))
                                .contains("620.125 TND", "agent municipal", "légalisation des signatures et les cachets")
                                .doesNotContain("Statut : ACTIF");
                    }
                    return "contrats/" + id + "/bail.pdf";
                });
        assertThatThrownBy(() -> contrats.genererEtArchiverPdf(id, LANDLORD_ID, false))
                .isInstanceOf(IllegalStateException.class);
        assertThat(contrats.getContrat(id, TENANT_ID, false).statut()).isEqualTo(StatutContrat.BROUILLON);
        assertThat(contrats.genererEtArchiverPdf(id, LANDLORD_ID, false).statut()).isEqualTo(StatutContrat.ACTIF);
    }

    @Test
    void paiementsConcurrentsEtWebhooksRetardes() {
        UUID bail = creerBail();
        when(documentStorageService.uploadPdf(anyString(), any(byte[].class))).thenReturn("bail.pdf");
        contrats.genererEtArchiverPdf(bail, LANDLORD_ID, false);
        var montant = new BigDecimal("620.125");
        var invalide = new PaiementInitRequest(bail, TypePaiement.LOYER, BigDecimal.ONE, null);
        assertThatThrownBy(() -> paiements.initierPaiement(invalide, TENANT_ID, false))
                .isInstanceOf(IllegalArgumentException.class);
        var demande = new PaiementInitRequest(bail, TypePaiement.LOYER, montant, null);
        var premier = paiements.initierPaiement(demande, TENANT_ID, false);
        assertThatThrownBy(() -> paiements.initierPaiement(demande, TENANT_ID, false))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> contrats.terminer(bail, LANDLORD_ID, false)).isInstanceOf(ConflictException.class);
        var echec = new PaiementWebhookRequest(premier.referenceTransaction(), StatutPaiement.ECHOUE);
        assertThat(paiements.traiterWebhook(echec, "test-webhook-secret").recu()).isNull();
        var paiement = paiements.initierPaiement(demande, TENANT_ID, false);
        var deviseErronee = new PaiementWebhookRequest(paiement.referenceTransaction(), StatutPaiement.VALIDE, montant, "EUR");
        assertThatThrownBy(() -> paiements.traiterWebhook(deviseErronee, "test-webhook-secret"))
                .isInstanceOf(ConflictException.class);
        var succes = new PaiementWebhookRequest(paiement.referenceTransaction(), StatutPaiement.VALIDE, montant, "TND");
        when(documentStorageService.uploadPdf(anyString(), any(byte[].class))).thenReturn("recu.pdf");
        var concurrent = CompletableFuture.supplyAsync(() -> paiements.traiterWebhook(succes, "test-webhook-secret"));
        var resultat = paiements.traiterWebhook(succes, "test-webhook-secret");
        assertThat(concurrent.join().recu().id()).isEqualTo(resultat.recu().id());
        var retard = new PaiementWebhookRequest(paiement.referenceTransaction(), StatutPaiement.ECHOUE);
        assertThat(paiements.traiterWebhook(retard, "test-webhook-secret").statut()).isEqualTo(StatutPaiement.VALIDE);
        assertThat(recuRepository.count()).isOne();
        verify(documentStorageService, times(2)).uploadPdf(anyString(), any(byte[].class));
        verify(eventProducer).publierEvenement("PAYMENT_VALIDATED", paiement.id(), LANDLORD_ID);
    }

    @Test
    void fullContractAndPaymentWorkflowWithIdempotentWebhook() throws Exception {
        when(housing.charger(HOUSING_ID)).thenReturn(new HousingClient.Logement(HOUSING_ID, LANDLORD_ID,
                "Studio", "Ariana", "STUDIO", new BigDecimal("620"), new BigDecimal("620"), true));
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
                  "dateDebut": "%s",
                  "dateFin": "%s"
                }
                """.formatted(HOUSING_ID, TENANT_ID, LANDLORD_ID, DEBUT, FIN);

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

        mockMvc.perform(get("/api/paiements").param("contratId", contratId)
                        .with(userToken(STRANGER_ID, "ROLE_USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/paiements/" + paiementId + "/recu")
                        .with(userToken(STRANGER_ID, "ROLE_USER")))
                .andExpect(status().isForbidden());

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
