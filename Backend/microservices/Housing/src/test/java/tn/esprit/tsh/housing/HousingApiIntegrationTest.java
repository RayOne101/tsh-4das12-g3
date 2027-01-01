package tn.esprit.tsh.housing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.minio.MinioClient;
import io.minio.RemoveObjectArgs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tn.esprit.tsh.housing.entity.ListingStatus;
import tn.esprit.tsh.housing.entity.ListingType;
import tn.esprit.tsh.housing.repository.HousingFavoriteRepository;
import tn.esprit.tsh.housing.repository.HousingListingRepository;
import tn.esprit.tsh.housing.repository.HousingPhotoRepository;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests d'intégration réels du microservice Housing :
 * contrôleur + sécurité Spring + service + JPA (H2 mode PostgreSQL) + mapper.
 * Seul le client MinIO est mocké pour ne jamais écrire dans le stockage partagé.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HousingApiIntegrationTest {

    private static final UUID OWNER = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID OTHER = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID STUDENT = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID ADMIN = UUID.fromString("44444444-4444-4444-4444-444444444444");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired HousingListingRepository listings;
    @Autowired HousingPhotoRepository photos;
    @Autowired HousingFavoriteRepository favorites;
    @MockBean MinioClient minioClient;

    @BeforeEach
    void cleanDatabase() {
        favorites.deleteAll();
        photos.deleteAll();
        listings.deleteAll();
    }

    // ---------- Helpers ----------

    private static JwtRequestPostProcessor user(UUID subject) {
        return jwt().jwt(j -> j.subject(subject.toString()));
    }

    private static JwtRequestPostProcessor admin() {
        // Reproduit les claims d'un vrai jeton Keycloak : le contrôleur vérifie aussi realm_access.roles.
        return jwt().jwt(j -> j.subject(ADMIN.toString())
                        .claim("realm_access", java.util.Map.of("roles", List.of("ROLE_ADMIN", "ROLE_USER"))))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private static String listingJson(String title, String city, String district, String type,
                                      String rent, boolean furnished, int bedrooms, String availableFrom) {
        return """
                {
                  "title": "%s",
                  "description": "Description de test %s",
                  "address": "%s, %s",
                  "city": "%s",
                  "district": "%s",
                  "rent": %s,
                  "furnished": %s,
                  "bedroomCount": %d,
                  "availableFrom": "%s",
                  "type": "%s"
                }
                """.formatted(title, title, district, city, city, district, rent, furnished, bedrooms, availableFrom, type);
    }

    private static String defaultListingJson(String title) {
        return listingJson(title, "Tunis", "La Marsa", "STUDIO", "850.000", true, 1, "2026-09-01");
    }

    private JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private UUID createListing(UUID owner, String json) throws Exception {
        MvcResult result = mvc.perform(post("/api/logements")
                        .with(user(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(body(result).get("id").asText());
    }

    private UUID createDefaultListing(UUID owner, String title) throws Exception {
        return createListing(owner, defaultListingJson(title));
    }

    private void approve(UUID id) throws Exception {
        mvc.perform(post("/api/logements/moderation/{id}/approve", id).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    private JsonNode uploadPhoto(UUID listingId, UUID authUser, String filename, String contentType, byte... content)
            throws Exception {
        // Le compte ADMIN doit porter ses rôles Keycloak (realm_access), pas seulement son sujet.
        JwtRequestPostProcessor auth = ADMIN.equals(authUser) ? admin() : user(authUser);
        MvcResult result = mvc.perform(multipart("/api/logements/{id}/photos", listingId)
                        .file(new MockMultipartFile("file", filename, contentType, content))
                        .with(auth))
                .andExpect(status().isCreated())
                .andReturn();
        return body(result);
    }

    /** Détail contractuel renvoyé par GET /api/logements/{id}. */
    private JsonNode getListing(UUID id, UUID viewer) throws Exception {
        MvcResult result = mvc.perform(get("/api/logements/{id}", id).with(user(viewer)))
                .andExpect(status().isOk())
                .andReturn();
        return body(result);
    }

    private JsonNode listingFromMine(UUID owner, UUID id) throws Exception {
        MvcResult result = mvc.perform(get("/api/logements/mes-annonces")
                        .param("size", "100")
                        .with(user(owner)))
                .andExpect(status().isOk())
                .andReturn();
        for (JsonNode node : body(result).get("content")) {
            if (id.toString().equals(node.get("id").asText())) {
                return node;
            }
        }
        throw new AssertionError("Annonce absente de mes-annonces: " + id);
    }

    private JsonNode publicListing(UUID id) throws Exception {
        MvcResult result = mvc.perform(get("/api/logements").param("size", "100"))
                .andExpect(status().isOk())
                .andReturn();
        for (JsonNode node : body(result).get("content")) {
            if (id.toString().equals(node.get("id").asText())) {
                return node;
            }
        }
        throw new AssertionError("Annonce absente de la liste publique: " + id);
    }

    private List<String> publicListIds() throws Exception {
        MvcResult result = mvc.perform(get("/api/logements").param("size", "50"))
                .andExpect(status().isOk())
                .andReturn();
        List<String> ids = new ArrayList<>();
        body(result).get("content").forEach(node -> ids.add(node.get("id").asText()));
        return ids;
    }

    private List<String> myListingIds(UUID owner) throws Exception {
        MvcResult result = mvc.perform(get("/api/logements/mes-annonces").with(user(owner)))
                .andExpect(status().isOk())
                .andReturn();
        List<String> ids = new ArrayList<>();
        body(result).get("content").forEach(node -> ids.add(node.get("id").asText()));
        return ids;
    }

    private List<String> moderationIds() throws Exception {
        MvcResult result = mvc.perform(get("/api/logements/moderation/en-attente").param("size", "50").with(admin()))
                .andExpect(status().isOk())
                .andReturn();
        List<String> ids = new ArrayList<>();
        body(result).get("content").forEach(node -> ids.add(node.get("id").asText()));
        return ids;
    }

    private JsonNode favoritesOf(UUID user) throws Exception {
        MvcResult result = mvc.perform(get("/api/logements/favoris").with(user(user)))
                .andExpect(status().isOk())
                .andReturn();
        return body(result);
    }

    // ---------- Cycle de vie, visibilité et photos ----------

    @Test
    void listingLifecycleFollowsModerationRules() throws Exception {
        UUID id = createDefaultListing(OWNER, "Studio Marsa centre");

        // Création : PENDING, propriétaire, aucune photo.
        var stored = listings.findById(id).orElseThrow();
        assertEquals(ListingStatus.PENDING, stored.getStatus());
        assertEquals(OWNER, stored.getOwnerId());
        assertEquals(0, photos.countByListingId(id));
        JsonNode detail = getListing(id, OWNER);
        assertEquals(id.toString(), detail.get("id").asText());
        assertEquals(OWNER.toString(), detail.get("proprietaireId").asText());
        assertEquals("Studio Marsa centre", detail.get("titre").asText());
        assertEquals("La Marsa, Tunis", detail.get("adresse").asText());
        assertEquals("STUDIO", detail.get("typeLogement").asText());
        assertTrue(detail.get("depotGarantie").isNull());
        assertFalse(detail.get("disponibilite").asBoolean());

        // Non publiée : invisible publiquement et pour un autre utilisateur.
        assertFalse(publicListIds().contains(id.toString()));
        mvc.perform(get("/api/logements/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"));
        mvc.perform(get("/api/logements/{id}", id).with(user(OTHER)))
                .andExpect(status().isNotFound());
        assertTrue(myListingIds(OWNER).contains(id.toString()));
        assertFalse(myListingIds(OTHER).contains(id.toString()));
        assertTrue(moderationIds().contains(id.toString()));

        // Ajout de 3 photos réelles (MinIO simulé) sur une annonce en attente.
        var p1 = uploadPhoto(id, OWNER, "salon.jpg", "image/jpeg", (byte) 1, (byte) 2);
        var p2 = uploadPhoto(id, OWNER, "cuisine.png", "image/png", (byte) 3, (byte) 4);
        var p3 = uploadPhoto(id, OWNER, "chambre.webp", "image/webp", (byte) 5, (byte) 6);
        assertTrue(p1.get("url").asText().startsWith("http://localhost:9000/tsh-housing/listings/" + id + "/"));
        assertTrue(p1.get("url").asText().endsWith(".jpg"));
        assertTrue(p2.get("url").asText().endsWith(".png"));
        assertTrue(p3.get("url").asText().endsWith(".webp"));
        assertEquals(3, photos.countByListingId(id));
        assertEquals("PENDING", listingFromMine(OWNER, id).get("status").asText());

        // Approbation admin => visible publiquement avec ses 3 photos.
        approve(id);
        assertTrue(publicListIds().contains(id.toString()));
        mvc.perform(get("/api/logements/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.proprietaireId").value(OWNER.toString()))
                .andExpect(jsonPath("$.titre").value("Studio Marsa centre"))
                .andExpect(jsonPath("$.typeLogement").value("STUDIO"));
        JsonNode published = publicListing(id);
        assertEquals("APPROVED", published.get("status").asText());
        assertEquals(3, published.get("photos").size());
        assertTrue(published.get("photos").get(0).get("url").asText()
                .startsWith("http://localhost:9000/tsh-housing/listings/"));

        // Un favori sur une annonce publiée fonctionne.
        mvc.perform(post("/api/logements/{id}/favori", id).with(user(STUDENT)))
                .andExpect(status().isCreated());
        assertEquals(1, favoritesOf(STUDENT).size());

        // Ajouter une photo à une annonce publiée la repasse en PENDING, donc hors favoris/public.
        var p4 = uploadPhoto(id, OWNER, "terrasse.png", "image/png", (byte) 7);
        assertEquals(4, photos.countByListingId(id));
        assertEquals("PENDING", listingFromMine(OWNER, id).get("status").asText());
        assertEquals(0, favoritesOf(STUDENT).size());
        assertFalse(publicListIds().contains(id.toString()));
        assertTrue(moderationIds().contains(id.toString()));
        assertTrue(p4.get("url").asText().length() > 50);

        // Ré-approbation puis suppression d'une photo => retour en PENDING et 3 photos restantes.
        approve(id);
        UUID photoId = UUID.fromString(p2.get("id").asText());
        mvc.perform(delete("/api/logements/{id}/photos/{photoId}", id, photoId).with(user(OWNER)))
                .andExpect(status().isNoContent());
        JsonNode afterDelete = listingFromMine(OWNER, id);
        assertEquals("PENDING", afterDelete.get("status").asText());
        assertEquals(3, photos.countByListingId(id));

        // Rejet : motif obligatoire, note conservée, visible par le propriétaire seulement.
        mvc.perform(post("/api/logements/moderation/{id}/reject", id).with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Un motif de refus est obligatoire"));
        mvc.perform(post("/api/logements/moderation/{id}/reject", id).with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Photos non conformes\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.moderationNote").value("Photos non conformes"));
        JsonNode rejected = listingFromMine(OWNER, id);
        assertEquals("REJECTED", rejected.get("status").asText());
        assertEquals("Photos non conformes", rejected.get("moderationNote").asText());
        mvc.perform(get("/api/logements/{id}", id)).andExpect(status().isNotFound());
        assertFalse(publicListIds().contains(id.toString()));

        // Modification propriétaire => PENDING et note effacée.
        mvc.perform(put("/api/logements/{id}", id).with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(listingJson("Studio rénové", "Tunis", "La Marsa", "APARTMENT", "900.000", true, 2, "2026-10-01")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.title").value("Studio rénové"))
                .andExpect(jsonPath("$.type").value("APARTMENT"));
        assertEquals(null, listings.findById(id).orElseThrow().getModerationNote());

        // Un autre utilisateur ne peut ni modifier ni retirer l'annonce.
        mvc.perform(put("/api/logements/{id}", id).with(user(OTHER))
                        .contentType(MediaType.APPLICATION_JSON).content(defaultListingJson("Tentative")))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/logements/{id}", id).with(user(OTHER)))
                .andExpect(status().isForbidden());

        // Retrait par modération d'une annonce publiée => REMOVED.
        approve(id);
        mvc.perform(post("/api/logements/moderation/{id}/remove", id).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REMOVED"));
        assertEquals(ListingStatus.REMOVED, listings.findById(id).orElseThrow().getStatus());

        // Après retrait logique : cachée du propriétaire, de "Mes annonces" et du public ; admin la voit.
        mvc.perform(get("/api/logements/{id}", id).with(user(OWNER))).andExpect(status().isNotFound());
        mvc.perform(get("/api/logements/{id}", id).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.titre").value("Studio rénové"));
        assertEquals(ListingStatus.REMOVED, listings.findById(id).orElseThrow().getStatus());
        assertFalse(myListingIds(OWNER).contains(id.toString()));
        assertFalse(publicListIds().contains(id.toString()));
        assertFalse(moderationIds().contains(id.toString()));
        mvc.perform(delete("/api/logements/{id}", id).with(user(OWNER)))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/logements/{id}", id).with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(defaultListingJson("Après retrait")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/logements/{id}/favori", id).with(user(STUDENT)))
                .andExpect(status().isNotFound());
    }

    // ---------- Favoris ----------

    @Test
    void favoritesOnlyListApprovedListingsAndCanBeRemoved() throws Exception {
        UUID approved = createDefaultListing(OWNER, "Annonce publiée");
        UUID pending = createDefaultListing(OWNER, "Annonce en attente");
        UUID rejected = createDefaultListing(OWNER, "Annonce refusée");
        approve(approved);
        mvc.perform(post("/api/logements/moderation/{id}/reject", rejected).with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Incomplète\"}"))
                .andExpect(status().isOk());

        // Impossible de mettre en favori une annonce non publiée.
        mvc.perform(post("/api/logements/{id}/favori", pending).with(user(STUDENT)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/logements/{id}/favori", rejected).with(user(STUDENT)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/logements/{id}/favori", UUID.randomUUID()).with(user(STUDENT)))
                .andExpect(status().isNotFound());

        // Favori sur annonce publiée + doublon.
        mvc.perform(post("/api/logements/{id}/favori", approved).with(user(STUDENT)))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/logements/{id}/favori", approved).with(user(STUDENT)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"));

        JsonNode favs = favoritesOf(STUDENT);
        assertEquals(1, favs.size());
        assertEquals(approved.toString(), favs.get(0).get("id").asText());
        assertEquals(0, favoritesOf(OTHER).size());

        // Un autre utilisateur ne peut pas retirer le favori de quelqu'un d'autre.
        mvc.perform(delete("/api/logements/{id}/favori", approved).with(user(OTHER)))
                .andExpect(status().isNotFound());
        assertEquals(1, favoritesOf(STUDENT).size());

        // Retrait par le titulaire.
        mvc.perform(delete("/api/logements/{id}/favori", approved).with(user(STUDENT)))
                .andExpect(status().isNoContent());
        assertEquals(0, favoritesOf(STUDENT).size());
        mvc.perform(delete("/api/logements/{id}/favori", approved).with(user(STUDENT)))
                .andExpect(status().isNotFound());

        // Un favori existant disparaît des favoris dès que l'annonce n'est plus APPROVED.
        mvc.perform(post("/api/logements/{id}/favori", approved).with(user(STUDENT)))
                .andExpect(status().isCreated());
        mvc.perform(put("/api/logements/{id}", approved).with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(defaultListingJson("Annonce modifiée")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
        assertEquals(0, favoritesOf(STUDENT).size());
    }

    // ---------- Recherche ----------

    @Test
    void searchAppliesEveryFilterAndOnlyReturnsApprovedListings() throws Exception {
        UUID studioTunis = createListing(OWNER, listingJson("Studio Tunis", "Tunis", "El Manar", "STUDIO", "600.000", true, 1, "2026-08-01"));
        UUID appartTunis = createListing(OWNER, listingJson("Appart Tunis", "Tunis", "El Manar", "APARTMENT", "1200.000", false, 3, "2026-10-01"));
        UUID maisonSousse = createListing(OWNER, listingJson("Maison Sousse", "Sousse", "Corniche", "HOUSE", "2000.000", true, 4, "2026-12-01"));
        UUID autreSfax = createListing(OWNER, listingJson("Autre Sfax", "Sfax", "Centre-ville", "OTHER", "400.000", false, 1, "2026-09-01"));
        UUID pendingTunis = createListing(OWNER, listingJson("Studio en attente", "Tunis", "El Manar", "STUDIO", "500.000", true, 1, "2026-08-01"));
        UUID removedTunis = createListing(OWNER, listingJson("Studio retiré", "Tunis", "El Manar", "STUDIO", "550.000", true, 1, "2026-08-01"));

        for (UUID id : List.of(studioTunis, appartTunis, maisonSousse, autreSfax, removedTunis)) {
            approve(id);
        }
        mvc.perform(post("/api/logements/moderation/{id}/remove", removedTunis).with(admin()))
                .andExpect(status().isOk());

        assertEquals(4, publicListIds().size());
        assertFalse(publicListIds().contains(pendingTunis.toString()));
        assertFalse(publicListIds().contains(removedTunis.toString()));

        // Filtre ville (insensible à la casse, partiel).
        mvc.perform(get("/api/logements/recherche").param("ville", "tunis"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // Quartier + type + loyer max + meublé + chambres min.
        MvcResult filtered = mvc.perform(get("/api/logements/recherche")
                        .param("quartier", "manar")
                        .param("type", "STUDIO")
                        .param("loyerMin", "500")
                        .param("loyerMax", "700")
                        .param("meuble", "true")
                        .param("chambresMin", "1"))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, body(filtered).get("totalElements").asInt());
        assertEquals(studioTunis.toString(), body(filtered).get("content").get(0).get("id").asText());

        // Disponibilité avant une date.
        mvc.perform(get("/api/logements/recherche").param("disponibleAvant", "2026-09-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // Loyer minimum > maximum => 400 RFC 7807.
        mvc.perform(get("/api/logements/recherche").param("loyerMin", "900").param("loyerMax", "600"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("loyer minimum")));

        // Type inconnu => 400.
        mvc.perform(get("/api/logements/recherche").param("type", "PENTHOUSE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Malformed request"));

        // Tri invalide => 400 (et non 500).
        mvc.perform(get("/api/logements").param("sort", "colonneInexistante,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid request"));
        mvc.perform(get("/api/logements/recherche").param("sort", "colonneInexistante,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid request"));
    }

    // ---------- Validation, photos et erreurs ----------

    @Test
    void validationErrorsFollowProblemDetailFormat() throws Exception {
        mvc.perform(post("/api/logements").with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.address").exists())
                .andExpect(jsonPath("$.errors.city").exists())
                .andExpect(jsonPath("$.errors.rent").exists())
                .andExpect(jsonPath("$.errors.availableFrom").exists())
                .andExpect(jsonPath("$.errors.type").exists());

        mvc.perform(post("/api/logements").with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"x\",\"rent\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.rent").exists());

        mvc.perform(post("/api/logements").with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rent\":\"pas-un-nombre\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Malformed request"));

        mvc.perform(post("/api/logements").with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Malformed request"));

        // Identifiant qui n'est pas un UUID.
        mvc.perform(get("/api/logements/pas-un-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Malformed request"));

        // Sujet JWT non UUID => 401.
        mvc.perform(get("/api/logements/mes-annonces").with(jwt().jwt(j -> j.subject("sans-uuid"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(containsString("UUID")));

        // Rejet sans corps ou avec motif trop long.
        UUID id = createDefaultListing(OWNER, "Annonce à modérer");
        mvc.perform(post("/api/logements/moderation/{id}/reject", id).with(admin()))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/logements/moderation/{id}/reject", id).with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"" + "x".repeat(1001) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors.note").exists());

        // Document OpenAPI : le schéma bearerAuth est bien déclaré dans components.
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"))
                .andExpect(jsonPath("$.components.schemas.ListingContractResponse.properties.proprietaireId").exists())
                .andExpect(jsonPath("$.components.schemas.ListingContractResponse.properties.depotGarantie").exists());
    }

    @Test
    void photoEndpointsValidateOwnershipFormatAndLimit() throws Exception {
        UUID id = createDefaultListing(OWNER, "Annonce photos");
        UUID otherListing = createDefaultListing(OTHER, "Annonce autre propriétaire");

        // MIME refusé et fichier vide.
        mvc.perform(multipart("/api/logements/{id}/photos", id)
                        .file(new MockMultipartFile("file", "note.txt", "text/plain", new byte[]{1}))
                        .with(user(OWNER)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("Format image")));
        mvc.perform(multipart("/api/logements/{id}/photos", id)
                        .file(new MockMultipartFile("file", "vide.png", "image/png", new byte[0]))
                        .with(user(OWNER)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("obligatoire")));
        mvc.perform(multipart("/api/logements/{id}/photos", id).with(user(OWNER)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Malformed request"));

        // Un autre utilisateur ne peut pas ajouter de photo.
        mvc.perform(multipart("/api/logements/{id}/photos", id)
                        .file(new MockMultipartFile("file", "a.png", "image/png", new byte[]{1}))
                        .with(user(OTHER)))
                .andExpect(status().isForbidden());

        // 6 photos acceptées, la 7e est refusée.
        for (int i = 1; i <= 6; i++) {
            var photo = uploadPhoto(id, OWNER, "p" + i + ".png", "image/png", (byte) i);
            assertTrue(photo.get("url").asText().contains("/tsh-housing/listings/" + id + "/"));
        }
        mvc.perform(multipart("/api/logements/{id}/photos", id)
                        .file(new MockMultipartFile("file", "p7.png", "image/png", new byte[]{9}))
                        .with(user(OWNER)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("6 photos")));
        assertEquals(6, photos.countByListingId(id));

        // Suppression : photo inexistante => 404, photo d'une autre annonce => 404, autre utilisateur => 403.
        var firstPhoto = listingFromMine(OWNER, id).get("photos").get(0);
        UUID firstPhotoId = UUID.fromString(firstPhoto.get("id").asText());
        mvc.perform(delete("/api/logements/{id}/photos/{photoId}", id, UUID.randomUUID()).with(user(OWNER)))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/logements/{id}/photos/{photoId}", otherListing, firstPhotoId).with(user(OTHER)))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/logements/{id}/photos/{photoId}", id, firstPhotoId).with(user(OTHER)))
                .andExpect(status().isForbidden());

        // Puis suppression légitime.
        mvc.perform(delete("/api/logements/{id}/photos/{photoId}", id, firstPhotoId).with(user(OWNER)))
                .andExpect(status().isNoContent());
        assertEquals(5, photos.countByListingId(id));
    }

    @Test
    void directDeletionByOwnerIsLogicalAndAuthIsEnforced() throws Exception {
        UUID id = createDefaultListing(OWNER, "Annonce à retirer");
        approve(id);

        // Anonymous refusé sur toutes les opérations protégées.
        mvc.perform(post("/api/logements").contentType(MediaType.APPLICATION_JSON).content(defaultListingJson("x")))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/logements/{id}", id).contentType(MediaType.APPLICATION_JSON).content(defaultListingJson("x")))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/logements/{id}", id)).andExpect(status().isUnauthorized());
        mvc.perform(multipart("/api/logements/{id}/photos", id)
                        .file(new MockMultipartFile("file", "a.png", "image/png", new byte[]{1})))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/logements/{id}/photos/{photoId}", id, UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/logements/{id}/favori", id)).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/logements/{id}/favori", id)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/logements/favoris")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/logements/mes-annonces")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/logements/moderation/en-attente")).andExpect(status().isUnauthorized());

        // Un utilisateur simple n'accède à aucune route de modération.
        mvc.perform(get("/api/logements/moderation/en-attente").with(user(STUDENT))).andExpect(status().isForbidden());
        mvc.perform(post("/api/logements/moderation/{id}/approve", id).with(user(STUDENT))).andExpect(status().isForbidden());
        mvc.perform(post("/api/logements/moderation/{id}/reject", id).with(user(STUDENT))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"x\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/logements/moderation/{id}/remove", id).with(user(STUDENT)))
                .andExpect(status().isForbidden());

        // Le propriétaire peut retirer logiquement son annonce.
        mvc.perform(delete("/api/logements/{id}", id).with(user(OWNER)))
                .andExpect(status().isNoContent());
        assertEquals(ListingStatus.REMOVED, listings.findById(id).orElseThrow().getStatus());
        assertFalse(publicListIds().contains(id.toString()));
        assertFalse(myListingIds(OWNER).contains(id.toString()));

        // Seule une annonce APPROVED peut être retirée par la modération.
        mvc.perform(post("/api/logements/moderation/{id}/remove", id).with(admin()))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/logements/moderation/{id}/approve", id).with(admin()))
                .andExpect(status().isConflict());
    }

    // ---------- Détail contractuel GET /api/logements/{id} ----------

    @Test
    void contractInfoReturnsExactFunctionalStructureForApprovedListing() throws Exception {
        String json = """
                {
                  "title": "Appartement S+2 à El Manar",
                  "description": "Appartement lumineux",
                  "address": "El Manar 2",
                  "city": "Tunis",
                  "district": "El Manar",
                  "rent": 850.00,
                  "depotGarantie": 1700.00,
                  "furnished": false,
                  "bedroomCount": 2,
                  "availableFrom": "%s",
                  "type": "APARTMENT"
                }
                """.formatted(LocalDate.now().minusDays(1));
        UUID id = createListing(OWNER, json);
        approve(id);

        MvcResult result = mvc.perform(get("/api/logements/{id}", id))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode info = body(result);

        Set<String> keys = new HashSet<>();
        info.fieldNames().forEachRemaining(keys::add);
        assertEquals(Set.of("id", "proprietaireId", "titre", "adresse", "typeLogement",
                "loyerMensuel", "depotGarantie", "disponibilite"), keys);

        assertEquals(id.toString(), info.get("id").asText());
        assertEquals(OWNER.toString(), info.get("proprietaireId").asText());
        assertEquals("Appartement S+2 à El Manar", info.get("titre").asText());
        assertEquals("El Manar 2, Tunis", info.get("adresse").asText());
        assertEquals("APARTMENT", info.get("typeLogement").asText());
        assertEquals(850.0, info.get("loyerMensuel").asDouble());
        assertEquals(1700.0, info.get("depotGarantie").asDouble());
        assertTrue(info.get("disponibilite").asBoolean());
    }

    @Test
    void contractInfoKeepsDepositNullableAndComputesRealAvailability() throws Exception {
        // Sans dépôt, disponible depuis le passé : visible seulement après approbation.
        UUID past = createListing(OWNER, listingJson("Sans dépôt", "Tunis", "Centre",
                "STUDIO", "600.000", true, 1, LocalDate.now().minusDays(1).toString()));

        JsonNode ownerView = getListing(past, OWNER);
        assertTrue(ownerView.get("depotGarantie").isNull());
        assertFalse(ownerView.get("disponibilite").asBoolean());
        mvc.perform(get("/api/logements/{id}", past)).andExpect(status().isNotFound());

        approve(past);
        JsonNode publicView = body(mvc.perform(get("/api/logements/{id}", past))
                .andExpect(status().isOk())
                .andReturn());
        assertTrue(publicView.get("depotGarantie").isNull());
        assertTrue(publicView.get("disponibilite").asBoolean());

        // Date de disponibilité future : publiée mais pas encore disponible.
        UUID future = createListing(OWNER, listingJson("Disponible plus tard", "Tunis", "Centre",
                "HOUSE", "1200.000", false, 3, LocalDate.now().plusDays(10).toString()));
        approve(future);
        JsonNode futureView = body(mvc.perform(get("/api/logements/{id}", future))
                .andExpect(status().isOk())
                .andReturn());
        assertTrue(futureView.get("depotGarantie").isNull());
        assertFalse(futureView.get("disponibilite").asBoolean());

        // Validation du dépôt négatif.
        mvc.perform(post("/api/logements").with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\",\"address\":\"a\",\"city\":\"c\",\"rent\":100,"
                                + "\"availableFrom\":\"2026-09-01\",\"type\":\"STUDIO\",\"deposit\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.deposit").exists());
    }

    @Test
    void contractInfoHonoursModerationVisibilityAndErrorCodes() throws Exception {
        UUID pending = createDefaultListing(OWNER, "Annonce en attente");

        // Le propriétaire et l'admin voient l'annonce non publiée ; les autres non (404).
        mvc.perform(get("/api/logements/{id}", pending).with(user(OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proprietaireId").value(OWNER.toString()))
                .andExpect(jsonPath("$.disponibilite").value(false));
        mvc.perform(get("/api/logements/{id}", pending).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(pending.toString()));
        mvc.perform(get("/api/logements/{id}", pending).with(user(OTHER)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"));
        mvc.perform(get("/api/logements/{id}", pending))
                .andExpect(status().isNotFound());

        // Annonce retirée : masquée au propriétaire, encore consultable par l'admin.
        approve(pending);
        mvc.perform(post("/api/logements/moderation/{id}/remove", pending).with(admin()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/logements/{id}", pending).with(user(OWNER)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/logements/{id}", pending).with(admin()))
                .andExpect(status().isOk());

        // UUID inexistant => 404.
        UUID unknown = UUID.randomUUID();
        mvc.perform(get("/api/logements/{id}", unknown))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"))
                .andExpect(jsonPath("$.detail").value(containsString(unknown.toString())));

        // UUID invalide => 400 RFC 7807.
        mvc.perform(get("/api/logements/pas-un-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Malformed request"));
    }

    @Test
    void updatePreservesDepositWhenAbsentAndAppliesExplicitValueOrNull() throws Exception {
        String createJson = """
                {
                  "title": "Studio avec dépôt",
                  "description": "Description",
                  "address": "Rue 1",
                  "city": "Tunis",
                  "district": "Centre",
                  "rent": 600.000,
                  "deposit": 1700.000,
                  "furnished": true,
                  "bedroomCount": 1,
                  "availableFrom": "2026-09-01",
                  "type": "STUDIO"
                }
                """;
        UUID id = createListing(OWNER, createJson);
        assertEquals(1700.0, getListing(id, OWNER).get("depotGarantie").asDouble());

        // PUT sans le champ deposit : le dépôt existant est conservé.
        String withoutDeposit = """
                {
                  "title": "Titre modifié sans toucher au dépôt",
                  "description": "Description",
                  "address": "Rue 1",
                  "city": "Tunis",
                  "district": "Centre",
                  "rent": 600.000,
                  "furnished": true,
                  "bedroomCount": 1,
                  "availableFrom": "2026-09-01",
                  "type": "STUDIO"
                }
                """;
        mvc.perform(put("/api/logements/{id}", id).with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(withoutDeposit))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Titre modifié sans toucher au dépôt"));
        assertEquals(1700.0, getListing(id, OWNER).get("depotGarantie").asDouble());

        // PUT avec un nouveau deposit : le dépôt est mis à jour.
        String withNewDeposit = withoutDeposit.replace("\"furnished\"", "\"deposit\": 2000.500,\n  \"furnished\"");
        mvc.perform(put("/api/logements/{id}", id).with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(withNewDeposit))
                .andExpect(status().isOk());
        assertEquals(2000.5, getListing(id, OWNER).get("depotGarantie").asDouble());

        // PUT avec deposit explicitement null : suppression du dépôt.
        String withExplicitNull = withoutDeposit.replace("\"furnished\"", "\"deposit\": null,\n  \"furnished\"");
        mvc.perform(put("/api/logements/{id}", id).with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(withExplicitNull))
                .andExpect(status().isOk());
        assertTrue(getListing(id, OWNER).get("depotGarantie").isNull());

        // Création sans champ deposit : valeur null, aucun dépôt inventé.
        UUID noDeposit = createDefaultListing(OWNER, "Création sans dépôt");
        assertTrue(getListing(noDeposit, OWNER).get("depotGarantie").isNull());
    }

    @Test
    void entityTypesAreAllSupported() throws Exception {
        int i = 0;
        for (ListingType type : ListingType.values()) {
            UUID id = createListing(OWNER, listingJson("Type " + type, "Tunis", "Centre",
                    type.name(), "700.000", true, 1, "2026-09-01"));
            approve(id);
            assertEquals(type, listings.findById(id).orElseThrow().getType());
            i++;
        }
        assertEquals(4, i);
        assertEquals(4, publicListIds().size());
    }

    // ---------- Modification et suppression par le propriétaire ----------

    @Test
    void updateByOwnerResetsToPendingForAnyFieldAndPreservesAccessRules() throws Exception {
        String initial = """
                {
                  "title": "Studio initial",
                  "description": "Description stable",
                  "address": "Rue 1",
                  "city": "Tunis",
                  "district": "Centre",
                  "rent": 600.000,
                  "deposit": 300.000,
                  "furnished": true,
                  "bedroomCount": 1,
                  "availableFrom": "2026-09-01",
                  "type": "STUDIO"
                }
                """;
        UUID id = createListing(OWNER, initial);

        // Annonce refusée avec motif : le PUT du seul titre repasse en PENDING et efface le motif.
        mvc.perform(post("/api/logements/moderation/{id}/reject", id).with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Motif à corriger\"}"))
                .andExpect(status().isOk());
        assertEquals("Motif à corriger", listings.findById(id).orElseThrow().getModerationNote());

        mvc.perform(put("/api/logements/{id}", id).with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(initial.replace("\"Studio initial\"", "\"Studio titre modifié\"")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.title").value("Studio titre modifié"));
        assertNull(listings.findById(id).orElseThrow().getModerationNote());
        JsonNode afterTitle = body(mvc.perform(get("/api/logements/{id}/details", id).with(user(OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.title").value("Studio titre modifié"))
                .andExpect(jsonPath("$.rent").value(600.0))
                .andExpect(jsonPath("$.moderationNote").doesNotExist())
                .andReturn());
        assertFalse(afterTitle.has("moderationNote"));

        // Annonce ré-approuvée : le PUT du seul loyer repasse aussi en PENDING, sans toucher au titre.
        approve(id);
        mvc.perform(put("/api/logements/{id}", id).with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(initial.replace("\"rent\": 600.000", "\"rent\": 725.500")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.title").value("Studio initial"));
        mvc.perform(get("/api/logements/{id}/details", id).with(user(OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.rent").value(725.5))
                .andExpect(jsonPath("$.title").value("Studio initial"));

        // Autre utilisateur refusé, anonyme non authentifié.
        mvc.perform(put("/api/logements/{id}", id).with(user(OTHER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(defaultListingJson("Tentative d’un autre")))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/logements/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(defaultListingJson("Tentative anonyme")))
                .andExpect(status().isUnauthorized());

        // L'admin conserve son droit de modification (et le PUT repasse aussi en PENDING).
        approve(id);
        mvc.perform(put("/api/logements/{id}", id).with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(defaultListingJson("Modérée par admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.title").value("Modérée par admin"));

        // Après suppression logique : plus modifiable, même par le propriétaire ou l'admin.
        mvc.perform(delete("/api/logements/{id}", id).with(user(OWNER)))
                .andExpect(status().isNoContent());
        mvc.perform(put("/api/logements/{id}", id).with(user(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(defaultListingJson("Après retrait")))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/logements/{id}", id).with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(defaultListingJson("Après retrait par admin")))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteByOwnerOrAdminIsLogicalKeepsPhotoAndRemovesFromAllLists() throws Exception {
        UUID id = createListing(OWNER, defaultListingJson("Annonce à retirer avec photo"));
        var photo = uploadPhoto(id, OWNER, "salon.png", "image/png", (byte) 1, (byte) 2);
        UUID photoId = UUID.fromString(photo.get("id").asText());
        approve(id);
        mvc.perform(post("/api/logements/{id}/favori", id).with(user(STUDENT)))
                .andExpect(status().isCreated());
        assertEquals(1, favoritesOf(STUDENT).size());

        // Un autre membre ne peut pas supprimer l'annonce ; l'anonyme est non authentifié.
        mvc.perform(delete("/api/logements/{id}", id).with(user(OTHER)))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/logements/{id}", id))
                .andExpect(status().isUnauthorized());

        // L'admin conserve son droit de suppression directe.
        UUID adminRemoved = createDefaultListing(OTHER, "Annonce retirée par admin");
        mvc.perform(delete("/api/logements/{id}", adminRemoved).with(admin()))
                .andExpect(status().isNoContent());
        assertEquals(ListingStatus.REMOVED, listings.findById(adminRemoved).orElseThrow().getStatus());
        assertFalse(myListingIds(OTHER).contains(adminRemoved.toString()));

        // Suppression par le propriétaire : logique, la photo (métadonnée et stockage) reste intacte.
        mvc.perform(delete("/api/logements/{id}", id).with(user(OWNER)))
                .andExpect(status().isNoContent());
        var stored = listings.findById(id).orElseThrow();
        assertEquals(ListingStatus.REMOVED, stored.getStatus());
        assertEquals(1, photos.countByListingId(id));
        assertTrue(photos.findById(photoId).isPresent());
        verify(minioClient, never()).removeObject(any(RemoveObjectArgs.class));

        // Disparition de partout : catalogue, mes annonces, favoris, fiche publique et propriétaire.
        assertFalse(publicListIds().contains(id.toString()));
        assertFalse(myListingIds(OWNER).contains(id.toString()));
        assertEquals(0, favoritesOf(STUDENT).size());
        mvc.perform(get("/api/logements/{id}/details", id)).andExpect(status().isNotFound());
        mvc.perform(get("/api/logements/{id}/details", id).with(user(OWNER)))
                .andExpect(status().isNotFound());

        // Seconde suppression : conflit ; un autre membre reste refusé.
        mvc.perform(delete("/api/logements/{id}", id).with(user(OWNER)))
                .andExpect(status().isConflict());
        mvc.perform(delete("/api/logements/{id}", id).with(user(OTHER)))
                .andExpect(status().isForbidden());

        // Plus aucune photo modifiable une fois l'annonce retirée.
        mvc.perform(delete("/api/logements/{id}/photos/{photoId}", id, photoId).with(user(OWNER)))
                .andExpect(status().isNotFound());
        mvc.perform(multipart("/api/logements/{id}/photos", id)
                        .file(new MockMultipartFile("file", "apres-retrait.png", "image/png", new byte[]{3}))
                        .with(user(OWNER)))
                .andExpect(status().isNotFound());
        assertEquals(1, photos.countByListingId(id));
    }

    @Test
    void photoChangesResetModerationAndEnforceOwnershipOnApprovedOrRemovedListings() throws Exception {
        UUID id = createDefaultListing(OWNER, "Annonce photos modifiées");
        UUID other = createDefaultListing(OTHER, "Autre annonce photos");
        approve(id);
        approve(other);

        // Un autre membre et un anonyme ne peuvent pas ajouter de photo à l'annonce.
        mvc.perform(multipart("/api/logements/{id}/photos", id)
                        .file(new MockMultipartFile("file", "intrus.png", "image/png", new byte[]{1}))
                        .with(user(OTHER)))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/logements/{id}/photos", id)
                        .file(new MockMultipartFile("file", "anonyme.png", "image/png", new byte[]{1})))
                .andExpect(status().isUnauthorized());

        // Ajout par le propriétaire sur une annonce APPROVED : PENDING et retrait du catalogue.
        var first = uploadPhoto(id, OWNER, "salon.png", "image/png", (byte) 1);
        assertEquals("PENDING", listingFromMine(OWNER, id).get("status").asText());
        assertFalse(publicListIds().contains(id.toString()));

        // L'admin garde le droit d'ajouter une photo ; l'annonce repasse aussi en PENDING.
        approve(id);
        var second = uploadPhoto(id, ADMIN, "cuisine.jpg", "image/jpeg", (byte) 2);
        assertEquals("PENDING", listingFromMine(OWNER, id).get("status").asText());
        assertFalse(publicListIds().contains(id.toString()));

        // Suppression : autre membre 403, anonyme 401, photo d'une autre annonce 404.
        approve(id);
        UUID firstId = UUID.fromString(first.get("id").asText());
        UUID secondId = UUID.fromString(second.get("id").asText());
        var foreign = uploadPhoto(other, OTHER, "autre.png", "image/png", (byte) 4);
        mvc.perform(delete("/api/logements/{id}/photos/{photoId}", id, firstId).with(user(OTHER)))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/logements/{id}/photos/{photoId}", id, firstId))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/logements/{id}/photos/{photoId}", id, UUID.fromString(foreign.get("id").asText()))
                        .with(user(OWNER)))
                .andExpect(status().isNotFound());
        assertEquals(2, photos.countByListingId(id));

        // Suppression par le propriétaire sur une annonce APPROVED : 204, PENDING, 1 photo restante.
        mvc.perform(delete("/api/logements/{id}/photos/{photoId}", id, firstId).with(user(OWNER)))
                .andExpect(status().isNoContent());
        assertEquals("PENDING", listingFromMine(OWNER, id).get("status").asText());
        assertEquals(1, photos.countByListingId(id));
        assertFalse(publicListIds().contains(id.toString()));

        // Annonce retirée : ajout et suppression de photo impossibles (404), photo conservée.
        approve(id);
        mvc.perform(delete("/api/logements/{id}", id).with(user(OWNER)))
                .andExpect(status().isNoContent());
        mvc.perform(multipart("/api/logements/{id}/photos", id)
                        .file(new MockMultipartFile("file", "retiree.png", "image/png", new byte[]{5}))
                        .with(user(OWNER)))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/logements/{id}/photos/{photoId}", id, secondId).with(user(OWNER)))
                .andExpect(status().isNotFound());
        assertEquals(1, photos.countByListingId(id));
    }

    // ---------- Détail complet GET /api/logements/{id}/details ----------

    @Test
    void detailsExposeFullListingWithPhotosPubliclyAndNeverModerationNote() throws Exception {
        UUID id = createListing(OWNER, """
                {
                  "title": "Appartement S+2 complet",
                  "description": "Lumineux et proche du campus",
                  "address": "12 rue des Oliviers",
                  "city": "Tunis",
                  "district": "El Manar",
                  "rent": 850.000,
                  "deposit": 1700.000,
                  "furnished": true,
                  "bedroomCount": 2,
                  "availableFrom": "2026-09-01",
                  "type": "APARTMENT"
                }
                """);
        // Les photos s'ajoutent avant l'approbation : ajouter une photo à une annonce
        // déjà publiée la repasse en vérification (PENDING).
        uploadPhoto(id, OWNER, "salon.png", "image/png", (byte) 1, (byte) 2);
        uploadPhoto(id, OWNER, "cuisine.jpg", "image/jpeg", (byte) 3);
        approve(id);

        // Accès public sans jeton : tous les champs + photos, jamais la note de modération.
        MvcResult result = mvc.perform(get("/api/logements/{id}/details", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.title").value("Appartement S+2 complet"))
                .andExpect(jsonPath("$.description").value("Lumineux et proche du campus"))
                .andExpect(jsonPath("$.address").value("12 rue des Oliviers"))
                .andExpect(jsonPath("$.city").value("Tunis"))
                .andExpect(jsonPath("$.district").value("El Manar"))
                .andExpect(jsonPath("$.rent").value(850.0))
                .andExpect(jsonPath("$.deposit").value(1700.0))
                .andExpect(jsonPath("$.furnished").value(true))
                .andExpect(jsonPath("$.bedroomCount").value(2))
                .andExpect(jsonPath("$.availableFrom").value("2026-09-01"))
                .andExpect(jsonPath("$.type").value("APARTMENT"))
                .andExpect(jsonPath("$.ownerId").value(OWNER.toString()))
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.moderationNote").doesNotExist())
                .andExpect(jsonPath("$.photos", hasSize(2)))
                .andExpect(jsonPath("$.photos[0].url", containsString("/tsh-housing/listings/" + id + "/")))
                .andExpect(jsonPath("$.photos[0].contentType").value("image/png"))
                .andExpect(jsonPath("$.photos[1].contentType").value("image/jpeg"))
                .andReturn();
        JsonNode body = body(result);
        assertFalse(body.has("moderationNote"));
        assertTrue(body.get("createdAt").asText().length() > 0);
        assertEquals("image/jpeg", body.get("photos").get(1).get("contentType").asText());

        // La réponse contractuelle GET /{id} reste inchangée (sans photos ni description).
        JsonNode contract = body(mvc.perform(get("/api/logements/{id}", id))
                .andExpect(status().isOk())
                .andReturn());
        assertFalse(contract.has("photos"));
        assertFalse(contract.has("description"));
        assertEquals(OWNER.toString(), contract.get("proprietaireId").asText());
    }

    @Test
    void detailsWithoutPhotoOrOptionalFieldsKeepNullsAndEmptyPhotoList() throws Exception {
        UUID id = createListing(OWNER, """
                {
                  "title": "Studio sans photo",
                  "address": "5 avenue Habib",
                  "city": "Sousse",
                  "rent": 600.000,
                  "furnished": false,
                  "bedroomCount": 1,
                  "availableFrom": "2026-10-01",
                  "type": "STUDIO"
                }
                """);
        approve(id);

        JsonNode detail = body(mvc.perform(get("/api/logements/{id}/details", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos", hasSize(0)))
                .andReturn());
        // Champs optionnels absents : null explicite, aucune valeur inventée.
        assertTrue(detail.get("description").isNull());
        assertTrue(detail.get("district").isNull());
        assertTrue(detail.get("deposit").isNull());
        assertEquals("STUDIO", detail.get("type").asText());
    }

    @Test
    void detailsHonourModerationVisibilityAndHideModerationNoteFromEveryone() throws Exception {
        UUID id = createDefaultListing(OWNER, "Annonce en attente détails");

        // PENDING : anonyme et autre membre => 404 ; propriétaire et admin => 200.
        mvc.perform(get("/api/logements/{id}/details", id)).andExpect(status().isNotFound());
        mvc.perform(get("/api/logements/{id}/details", id).with(user(OTHER)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"));
        mvc.perform(get("/api/logements/{id}/details", id).with(user(OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.moderationNote").doesNotExist());
        mvc.perform(get("/api/logements/{id}/details", id).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moderationNote").doesNotExist());

        // REMOVED : propriétaire, autre membre et anonyme => 404 ; admin uniquement.
        approve(id);
        mvc.perform(post("/api/logements/moderation/{id}/remove", id).with(admin()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/logements/{id}/details", id).with(user(OWNER))).andExpect(status().isNotFound());
        mvc.perform(get("/api/logements/{id}/details", id).with(user(OTHER))).andExpect(status().isNotFound());
        mvc.perform(get("/api/logements/{id}/details", id)).andExpect(status().isNotFound());
        mvc.perform(get("/api/logements/{id}/details", id).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REMOVED"))
                .andExpect(jsonPath("$.moderationNote").doesNotExist());

        // REJECTED avec motif : propriétaire et admin voient la fiche, jamais le motif.
        UUID rejected = createDefaultListing(OWNER, "Annonce refusée détails");
        mvc.perform(post("/api/logements/moderation/{id}/reject", rejected).with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Motif interne confidentiel\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        MvcResult ownerView = mvc.perform(get("/api/logements/{id}/details", rejected).with(user(OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.moderationNote").doesNotExist())
                .andReturn();
        assertFalse(ownerView.getResponse().getContentAsString(StandardCharsets.UTF_8).contains("Motif interne"));
        MvcResult adminView = mvc.perform(get("/api/logements/{id}/details", rejected).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moderationNote").doesNotExist())
                .andReturn();
        assertFalse(adminView.getResponse().getContentAsString(StandardCharsets.UTF_8).contains("Motif interne"));
        mvc.perform(get("/api/logements/{id}/details", rejected)).andExpect(status().isNotFound());
        mvc.perform(get("/api/logements/{id}/details", rejected).with(user(OTHER))).andExpect(status().isNotFound());

        // UUID inexistant => 404 ; UUID invalide => 400 RFC 7807.
        mvc.perform(get("/api/logements/{id}/details", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"));
        mvc.perform(get("/api/logements/pas-un-uuid/details"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Malformed request"));
    }
}
