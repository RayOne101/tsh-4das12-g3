package tn.esprit.tsh.marketplace.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tn.esprit.tsh.marketplace.repository.AnnonceMeubleRepository;
import tn.esprit.tsh.marketplace.repository.DemandeMeubleRepository;
import tn.esprit.tsh.marketplace.repository.MessageMeubleRepository;
import tn.esprit.tsh.marketplace.repository.PaiementMeubleRepository;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnnonceMeubleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaiementMeubleRepository paiementRepository;

    @Autowired
    private MessageMeubleRepository messageRepository;

    @Autowired
    private DemandeMeubleRepository demandeRepository;

    @Autowired
    private AnnonceMeubleRepository annonceRepository;

    @MockBean
    private JwtDecoder jwtDecoder;

    private final UUID sellerId = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private final UUID buyerId = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private final UUID adminId = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @BeforeEach
    void cleanDb() {
        paiementRepository.deleteAll();
        messageRepository.deleteAll();
        demandeRepository.deleteAll();
        annonceRepository.deleteAll();
    }

    @Test
    void listWithoutTokenReturns401AndAnyAuthenticatedUserCanViewAll() throws Exception {
        mockMvc.perform(get("/api/meubles/annonces"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/meubles/annonces")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()))))
                .andExpect(status().isOk());
    }

    @Test
    void createWithMissingTitleReturns400WithFieldError() throws Exception {
        String invalidBody = """
                {
                  "categorie": "SALON",
                  "typeOffre": "VENTE",
                  "etat": "NEUF",
                  "prix": 150,
                  "ville": "Tunis"
                }
                """;

        mockMvc.perform(post("/api/meubles/annonces")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()).claim("name", "Etudiant")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.titre").exists());
    }

    @Test
    void createExchangeWithoutEchangeContreReturns400() throws Exception {
        String body = """
                {
                  "titre": "Lit simple",
                  "categorie": "CHAMBRE",
                  "typeOffre": "ECHANGE",
                  "etat": "BON_ETAT",
                  "prix": 0,
                  "ville": "Ariana"
                }
                """;

        mockMvc.perform(post("/api/meubles/annonces")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()).claim("name", "Etudiant")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void fullCrudSearchDemandeAndRbacWorkflow() throws Exception {
        String createBody = """
                {
                  "titre": "Canape 3 places velours",
                  "description": "Tres bon etat",
                  "categorie": "SALON",
                  "typeOffre": "VENTE",
                  "etat": "TRES_BON_ETAT",
                  "prix": 420,
                  "ville": "Tunis"
                }
                """;

        MvcResult createdResult = mockMvc.perform(post("/api/meubles/annonces")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()).claim("name", "Vendeur Test")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.statut").value("ACTIVE"))
                .andReturn();

        JsonNode created = objectMapper.readTree(createdResult.getResponse().getContentAsString());
        String annonceId = created.get("id").asText();

        // Recherche filtree + pagination
        mockMvc.perform(get("/api/meubles/annonces/recherche")
                        .param("categorie", "SALON")
                        .param("ville", "Tunis")
                        .param("prixMax", "500")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(annonceId));

        // Modification interdite pour un autre utilisateur (403)
        mockMvc.perform(put("/api/meubles/annonces/" + annonceId)
                        .with(jwt().jwt(j -> j.subject(buyerId.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isForbidden());

        // Acheteur envoie une demande puis vendeur l'accepte -> annonce passe a RESERVEE
        MvcResult demandeResult = mockMvc.perform(post("/api/meubles/annonces/" + annonceId + "/demandes")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()).claim("name", "Acheteur Test")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prixPropose": 390, "message": "Je peux passer demain"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"))
                .andReturn();

        String demandeId = objectMapper.readTree(demandeResult.getResponse().getContentAsString()).get("id").asText();

        // Doublon de demande en attente -> 400 avec detail ProblemDetail
        mockMvc.perform(post("/api/meubles/annonces/" + annonceId + "/demandes")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()).claim("name", "Acheteur Test")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prixPropose": 390, "message": "Deuxieme essai"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").exists());

        mockMvc.perform(patch("/api/meubles/demandes/" + demandeId + "/accepter")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ACCEPTEE"));

        mockMvc.perform(get("/api/meubles/annonces/" + annonceId)
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("RESERVEE"));

        // L'acheteur dont la demande a ete acceptee peut finaliser le paiement meme en statut RESERVEE
        mockMvc.perform(post("/api/meubles/annonces/" + annonceId + "/payer")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()).claim("name", "Acheteur Test")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"methode": "D17", "adresseLivraison": "Tunis"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("PAYE"));

        // Suppression autorisee pour admin -> 204 puis 404
        mockMvc.perform(delete("/api/meubles/annonces/" + annonceId)
                        .with(jwt()
                                .jwt(j -> j.subject(adminId.toString())
                                        .claim("realm_access", Map.of("roles", List.of("ROLE_ADMIN"))))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/meubles/annonces/" + annonceId)
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()))))
                .andExpect(status().isNotFound());
    }
}
