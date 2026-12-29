package tn.esprit.tsh.marketplace.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tn.esprit.tsh.marketplace.repository.AnnonceMeubleRepository;
import tn.esprit.tsh.marketplace.repository.DemandeMeubleRepository;
import tn.esprit.tsh.marketplace.repository.MessageMeubleRepository;
import tn.esprit.tsh.marketplace.repository.NotificationMeubleRepository;
import tn.esprit.tsh.marketplace.repository.PaiementMeubleRepository;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaiementAndDiscussionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private NotificationMeubleRepository notificationRepository;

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

    @BeforeEach
    void cleanDb() {
        notificationRepository.deleteAll();
        paiementRepository.deleteAll();
        messageRepository.deleteAll();
        demandeRepository.deleteAll();
        annonceRepository.deleteAll();
    }

    @Test
    void venteTriggersSimulatedPaymentAndMarksAnnonceSold() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/meubles/annonces")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()).claim("name", "Vendeur")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "titre": "Chaise ergonomique",
                                  "categorie": "BUREAU",
                                  "typeOffre": "VENTE",
                                  "etat": "TRES_BON_ETAT",
                                  "prix": 180,
                                  "ville": "Tunis"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        String annonceId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/meubles/annonces/" + annonceId + "/payer")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()).claim("name", "Acheteur")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "methode": "CARTE_BANCAIRE",
                                  "titulaireCarte": "Etudiant TSH",
                                  "numeroCarte": "4242 4242 4242 4242",
                                  "expirationCarte": "12/28",
                                  "cvv": "123",
                                  "adresseLivraison": "Campus El Manar"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("PAYE"))
                .andExpect(jsonPath("$.montant").value(180))
                .andExpect(jsonPath("$.carteMasquee").value("**** **** **** 4242"))
                .andExpect(jsonPath("$.referenceTransaction").exists());

        mockMvc.perform(get("/api/meubles/annonces/" + annonceId)
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("VENDUE"));

        mockMvc.perform(get("/api/meubles/paiements/achats")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].annonceId").value(annonceId));
    }

    @Test
    void echangeSupportsTwoWayDiscussionAndRejectsPayment() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/meubles/annonces")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()).claim("name", "Vendeur Lit")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "titre": "Lit 1 place",
                                  "categorie": "CHAMBRE",
                                  "typeOffre": "ECHANGE",
                                  "echangeContre": "Table de bureau",
                                  "etat": "BON_ETAT",
                                  "prix": 0,
                                  "ville": "Sousse"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        String annonceId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        // Paiement refuse sur ECHANGE
        mockMvc.perform(post("/api/meubles/annonces/" + annonceId + "/payer")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()).claim("name", "Acheteur")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"methode": "D17"}
                                """))
                .andExpect(status().isBadRequest());

        // Emetteur envoie un message au vendeur
        mockMvc.perform(post("/api/meubles/annonces/" + annonceId + "/messages")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()).claim("name", "Emetteur")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contenu": "Bonjour, j'ai une table de bureau a echanger !"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.destinataireId").value(sellerId.toString()));

        // Vendeur repond a l'emetteur
        mockMvc.perform(post("/api/meubles/annonces/" + annonceId + "/messages")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()).claim("name", "Vendeur Lit")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "destinataireId": "22222222-2222-2222-2222-222222222222",
                                  "contenu": "Super, on se voit demain a 15h ?"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.destinataireId").value(buyerId.toString()));

        // Lecture de la discussion complete (2 messages)
        mockMvc.perform(get("/api/meubles/annonces/" + annonceId + "/messages")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/api/meubles/discussions")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].annonceId").value(annonceId))
                .andExpect(jsonPath("$[0].jeSuisVendeur").value(true));
    }

    @Test
    void vendeurNePeutPasDemarrerDiscussion() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/meubles/annonces")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()).claim("name", "Vendeur")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "titre": "Chaise vendeur",
                                  "categorie": "BUREAU",
                                  "typeOffre": "VENTE",
                                  "etat": "BON_ETAT",
                                  "prix": 180,
                                  "ville": "Tunis"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String annonceId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/meubles/annonces/" + annonceId + "/messages")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()).claim("name", "Vendeur")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"destinataireId": "%s", "contenu": "Bonjour, cette chaise est disponible ?"}
                                """.formatted(buyerId)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/meubles/annonces/" + annonceId + "/messages")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()).claim("name", "Acheteur")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contenu": "Bonjour, je suis interessé"}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/meubles/annonces/" + annonceId + "/messages")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()).claim("name", "Acheteur")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contenu": "Je peux passer demain"}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/meubles/annonces/" + annonceId + "/messages")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()).claim("name", "Vendeur")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"destinataireId": "%s", "contenu": "Parfait, a demain"}
                                """.formatted(buyerId)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/meubles/discussions")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].annonceId").value(annonceId))
                .andExpect(jsonPath("$[0].interlocuteurId").value(buyerId.toString()));

        mockMvc.perform(get("/api/meubles/annonces/" + annonceId + "/messages")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void paiementCarteRefuseeRetourneEcheuEtConserveAnnonceActive() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/meubles/annonces")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()).claim("name", "Vendeur")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "titre": "Chaise payement",
                                  "categorie": "BUREAU",
                                  "typeOffre": "VENTE",
                                  "etat": "BON_ETAT",
                                  "prix": 180,
                                  "ville": "Tunis"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String annonceId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/meubles/annonces/" + annonceId + "/payer")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()).claim("name", "Acheteur")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "methode": "CARTE_BANCAIRE",
                                  "titulaireCarte": "Etudiant TSH",
                                  "numeroCarte": "4242 4242 4242 4241",
                                  "expirationCarte": "12/28",
                                  "cvv": "123"
                                }
                                """))
                .andExpect(status().is(402))
                .andExpect(jsonPath("$.statut").value("ECHOU"))
                .andExpect(jsonPath("$.montant").value(180));

        mockMvc.perform(get("/api/meubles/annonces/" + annonceId)
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ACTIVE"));

        mockMvc.perform(get("/api/meubles/paiements/achats")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].statut").value("ECHOU"));
    }

    @Test
    void notificationsAreCreatedForMessagesDemandesAcceptationAndPaiement() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/meubles/annonces")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()).claim("name", "Rami Ramroum")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "titre": "Meuble chaussure",
                                  "categorie": "RANGEMENT",
                                  "typeOffre": "DON",
                                  "etat": "BON_ETAT",
                                  "prix": 0,
                                  "ville": "Bizerte"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String annonceId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        // Buyer sends a demande -> seller receives DEMANDE_RECUE (unread) + buyer has DEMANDE_ENVOYEE
        MvcResult demandeRes = mockMvc.perform(post("/api/meubles/annonces/" + annonceId + "/demandes")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()).claim("name", "Eya Mchirgui")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message": "Je souhaite recuperer ce meuble"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String demandeId = objectMapper.readTree(demandeRes.getResponse().getContentAsString()).get("id").asText();

        // Buyer sends a message -> seller receives MESSAGE_RECU (unread)
        mockMvc.perform(post("/api/meubles/annonces/" + annonceId + "/messages")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()).claim("name", "Eya Mchirgui")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contenu": "Disponible ce soir ?"}
                                """))
                .andExpect(status().isCreated());

        // Seller has 2 unread notifications (DEMANDE_RECUE + MESSAGE_RECU)
        mockMvc.perform(get("/api/meubles/notifications/unread-count")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2));

        // Seller accepts demande -> buyer receives DEMANDE_ACCEPTEE (unread)
        mockMvc.perform(patch("/api/meubles/demandes/" + demandeId + "/accepter")
                        .with(jwt().jwt(j -> j.subject(sellerId.toString()))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/meubles/notifications/unread-count")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));

        mockMvc.perform(patch("/api/meubles/notifications/lire-tout")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/meubles/notifications/unread-count")
                        .with(jwt().jwt(j -> j.subject(buyerId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));
    }
}
