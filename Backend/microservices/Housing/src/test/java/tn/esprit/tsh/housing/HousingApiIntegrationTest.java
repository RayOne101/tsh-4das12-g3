package tn.esprit.tsh.housing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.minio.MinioClient;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
        MvcResult result = mvc.perform(multipart("/api/logements/{id}/photos", listingId)
                        .file(new MockMultipartFile("file", filename, contentType, content))
                        .with(user(authUser)))
                .andExpect(status().isCreated())
                .andReturn();
        return body(result);
    }

    private JsonNode getListing(UUID id, UUID viewer) throws Exception {
        MvcResult result = mvc.perform(get("/api/logements/{id}", id).with(user(viewer)))
                .andExpect(status().isOk())
                .andReturn();
        return body(result);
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
        assertEquals(ListingStatus.PENDING, listings.findById(id).orElseThrow().getStatus());
        JsonNode created = getListing(id, OWNER);
        assertEquals("PENDING", created.get("status").asText());
        assertEquals(OWNER.toString(), created.get("ownerId").asText());
        assertEquals(0, created.get("photos").size());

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
        assertEquals(3, getListing(id, OWNER).get("photos").size());
        assertEquals("PENDING", getListing(id, OWNER).get("status").asText());

        // Approbation admin => visible publiquement avec ses 3 photos.
        approve(id);
        assertTrue(publicListIds().contains(id.toString()));
        mvc.perform(get("/api/logements/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.photos", hasSize(3)))
                .andExpect(jsonPath("$.photos[0].url", startsWith("http://localhost:9000/tsh-housing/listings/")));

        // Un favori sur une annonce publiée fonctionne.
        mvc.perform(post("/api/logements/{id}/favori", id).with(user(STUDENT)))
                .andExpect(status().isCreated());
        assertEquals(1, favoritesOf(STUDENT).size());

        // Ajouter une photo à une annonce publiée la repasse en PENDING, donc hors favoris/public.
        var p4 = uploadPhoto(id, OWNER, "terrasse.png", "image/png", (byte) 7);
        assertEquals(4, getListing(id, OWNER).get("photos").size());
        assertEquals("PENDING", getListing(id, OWNER).get("status").asText());
        assertEquals(0, favoritesOf(STUDENT).size());
        assertFalse(publicListIds().contains(id.toString()));
        assertTrue(moderationIds().contains(id.toString()));
        assertTrue(p4.get("url").asText().length() > 50);

        // Ré-approbation puis suppression d'une photo => retour en PENDING et 3 photos restantes.
        approve(id);
        UUID photoId = UUID.fromString(p2.get("id").asText());
        mvc.perform(delete("/api/logements/{id}/photos/{photoId}", id, photoId).with(user(OWNER)))
                .andExpect(status().isNoContent());
        JsonNode afterDelete = getListing(id, OWNER);
        assertEquals("PENDING", afterDelete.get("status").asText());
        assertEquals(3, afterDelete.get("photos").size());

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
        JsonNode rejected = getListing(id, OWNER);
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
                .andExpect(jsonPath("$.status").value("REMOVED"));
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
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"));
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
        assertEquals(6, getListing(id, OWNER).get("photos").size());

        // Suppression : photo inexistante => 404, photo d'une autre annonce => 404, autre utilisateur => 403.
        var firstPhoto = getListing(id, OWNER).get("photos").get(0);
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
        assertEquals(5, getListing(id, OWNER).get("photos").size());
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
}
