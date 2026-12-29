package tn.esprit.tsh.transport;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import feign.FeignException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.tsh.transport.integration.UserProfileClient;
import tn.esprit.tsh.transport.payment.StripeTestPayments;
import tn.esprit.tsh.transport.payment.StripeTestPayments.PaymentIntent;

@SpringBootTest(properties = {
        "spring.datasource.url=${TRANSPORT_TEST_DB_URL:jdbc:h2:mem:transport_test;MODE=PostgreSQL}",
        "spring.datasource.username=${TRANSPORT_TEST_DB_USER:sa}",
        "spring.datasource.password=",
        "eureka.client.enabled=false",
        "transport.events.enabled=false"
})
@AutoConfigureMockMvc
class TransportApplicationTests {

    private static final String STATUS_URL = "/api/transports/status";
    private static final String FURNITURE_PHOTO = "data:image/png;base64,"
            + "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/l8sAAAAASUVORK5CYII=";
    private static final String ATTACHMENT_TEST_PROFILE = """
            {"name":"Transport réservations","phone":"+21612345678","city":"Tunis","zones":"Tunis",
             "vehicle":"Camionnette","capacity":5,"baseRate":40,"availability":"Lundi","helperIncluded":false}
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcClient jdbc;

    @MockBean
    private JwtDecoder jwtDecoder;

    @MockBean
    private StripeTestPayments stripePayments;

    @MockBean
    private UserProfileClient userProfiles;

    @Test
    @Transactional
    void usesUserProfileNameWhenCreatingATransportRequest() throws Exception {
        String student = token("student-user-profile", "ROLE_USER");
        when(userProfiles.currentProfile(student)).thenReturn(new UserProfileClient.UserProfile("Nom du profil User"));

        send("/demandes", student, """
                {"fromCity":"Tunis","toCity":"Ariana","date":"%s","volumeDescription":"Deux cartons"}
                """.formatted(LocalDate.now(ZoneId.of("Africa/Tunis")).plusDays(3)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.studentName").value("Nom du profil User"));
        verify(userProfiles).currentProfile(student);
    }

    @Test
    @Transactional
    void acceptsATransportRequestWhenUserIsUnavailable() throws Exception {
        String student = token("student-user-unavailable", "ROLE_USER");
        FeignException unavailable = mock(FeignException.class);
        when(userProfiles.currentProfile(student)).thenThrow(unavailable);

        send("/demandes", student, """
                {"fromCity":"Tunis","toCity":"Ariana","date":"%s","volumeDescription":"Deux cartons"}
                """.formatted(LocalDate.now(ZoneId.of("Africa/Tunis")).plusDays(3)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.studentName").value("Étudiant"));
    }

    @Test
    void mapsResolverRequiresAuthenticationAndAcceptsOnlyMapsLinks() throws Exception {
        String path = "/api/transports/cartes/resolve";
        String url = "https://www.google.com/maps/search/?api=1&query=Tunis";
        String body = json.createObjectNode().put("url", url).toString();
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        String student = token("maps-resolver-student", "ROLE_USER");
        send("/cartes/resolve", student, body).andExpect(status().isOk()).andExpect(jsonPath("$.url").value(url));
        send("/cartes/resolve", student, "{}").andExpect(status().isBadRequest());
        send("/cartes/resolve", student, "{\"url\":\"https://www.google.com/search?q=Tunis\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void exposesSwaggerAndDocumentsBearerAuthentication() throws Exception {
        mvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.servers[0].url").value("/"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.paths['/api/transports/status'].get").exists())
                .andExpect(jsonPath("$.paths['/api/transports/profils'].get.security").isEmpty())
                .andExpect(jsonPath("$.paths['/api/transports/profils'].post").exists());
    }

    @Test
    void refusesMissingOrInvalidToken() throws Exception {
        when(jwtDecoder.decode("invalid")).thenThrow(new BadJwtException("Invalid token"));

        mvc.perform(get(STATUS_URL)).andExpect(status().isUnauthorized());
        mvc.perform(get(STATUS_URL).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void returnsStatusForAuthenticatedUser() throws Exception {
        Jwt jwt = Jwt.withTokenValue("valid")
                .header("alg", "RS256")
                .subject("test-user")
                .claim("realm_access", Map.of("roles", List.of("ROLE_USER")))
                .build();
        when(jwtDecoder.decode("valid")).thenReturn(jwt);

        mvc.perform(get(STATUS_URL).header("Authorization", "Bearer valid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.service").value("Transport"))
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void allowsPublicProfileSearchAndRequiresAuthenticationToPublish() throws Exception {
        mvc.perform(get("/api/transports/profils"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        mvc.perform(get("/api/transports/profils/00000000-0000-0000-0000-000000000000"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/transports/profils"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void updatesDeactivatesAndRepublishesTheSameProfile() throws Exception {
        String owner = token("crud-profile-owner", "ROLE_USER", "ROLE_TRANSPORTEUR");
        String other = token("crud-profile-other", "ROLE_USER", "ROLE_TRANSPORTEUR");
        var profile = json.createObjectNode()
                .put("name", "Transport CRUD").put("phone", "+21612345678").put("city", "Tunis").put("zones", "El Menzah")
                .put("vehicle", "Camionnette").put("capacity", 5).put("baseRate", 40)
                .put("availability", "Lundi").put("helperIncluded", false);
        edit("/mon-profil", owner, profile.toString()).andExpect(status().isNotFound());
        send("/profils", owner, profile.deepCopy().put("phone", "12345678").toString())
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.phone").isString());
        for (String whitespace : List.of(" \t ", "\u2003", "\u00a0")) {
            String blankProfile = profile.deepCopy()
                    .put("name", whitespace).put("city", whitespace).put("zones", whitespace)
                    .put("vehicle", whitespace).put("availability", whitespace).toString();
            send("/profils", owner, blankProfile).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.name").isString())
                    .andExpect(jsonPath("$.errors.city").isString())
                    .andExpect(jsonPath("$.errors.zones").isString())
                    .andExpect(jsonPath("$.errors.vehicle").isString())
                    .andExpect(jsonPath("$.errors.availability").isString());
        }
        String profileId = id(send("/profils", owner, profile.toString()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").value("+21612345678")));
        String publicProfile = "/api/transports/profils/" + profileId;
        send("/profils", owner, profile.toString()).andExpect(status().isConflict());
        edit("/mon-profil", other, profile.toString()).andExpect(status().isNotFound());
        mvc.perform(delete("/api/transports/mon-profil").header("Authorization", other))
                .andExpect(status().isNoContent());
        mvc.perform(get(publicProfile)).andExpect(status().isOk()).andExpect(jsonPath("$.phone").doesNotExist());

        String changed = profile
                .put("city", "\u00a0Douz\u202f").put("zones", "Zaafrane").put("vehicle", "Fourgon CRUD")
                .put("phone", "+21687654321").put("helperIncluded", true).toString();
        edit("/mon-profil", owner, profile.deepCopy().put("name", "\u2003\u00a0").toString())
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.name").isString());
        edit("/mon-profil", owner, changed).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(profileId)).andExpect(jsonPath("$.city").value("Douz"))
                .andExpect(jsonPath("$.phone").value("+21687654321"));
        mvc.perform(get(publicProfile)).andExpect(status().isOk()).andExpect(jsonPath("$.city").value("Douz"))
                .andExpect(jsonPath("$.phone").doesNotExist());
        String search = "/api/transports/profils?city=zaafrane&vehicle=fourgon&helperIncluded=true";
        mvc.perform(get(search)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(profileId)).andExpect(jsonPath("$[0].phone").doesNotExist());
        mvc.perform(get("/api/transports/profils").param("maxRate", "39"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id == '" + profileId + "')]").isEmpty());
        mvc.perform(get("/api/transports/profils").param("maxRate", "40"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id == '" + profileId + "')]").isNotEmpty());
        mvc.perform(get("/api/transports/profils").param("minCapacity", "6"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id == '" + profileId + "')]").isEmpty());
        mvc.perform(get("/api/transports/profils").param("minCapacity", "5"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id == '" + profileId + "')]").isNotEmpty());
        String citySearch = "/api/transports/profils";
        mvc.perform(get(citySearch).param("city", "\u00a0Douz\u202f").param("vehicle", "\u00a0fourgon\u202f"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(profileId));
        jdbc.sql("UPDATE transporter_profiles SET city = :city WHERE id = :id")
                .param("city", "\u00a0Douz\u202f").param("id", UUID.fromString(profileId)).update();
        mvc.perform(get(citySearch).param("city", "Douz"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(profileId));

        mvc.perform(delete("/api/transports/mon-profil").header("Authorization", owner))
                .andExpect(status().isNoContent());
        mvc.perform(get(publicProfile)).andExpect(status().isNotFound());
        mvc.perform(get(search)).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/transports/mon-profil").header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        edit("/mon-profil", owner, changed).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(profileId)).andExpect(jsonPath("$.active").value(true));
        mvc.perform(get(publicProfile)).andExpect(status().isOk());
    }

    @Test
    void aLandlordCanBecomeATransporterAndBookOnlyTheStudentsOwnQuote() throws Exception {
        String student = token("student", "ROLE_USER");
        String anotherStudent = token("another-student", "ROLE_USER");
        String landlord = token("landlord", "ROLE_USER", "ROLE_PROPRIETAIRE");
        String carrier = token("carrier", "ROLE_USER", "ROLE_TRANSPORTEUR");
        String profile = """
                {"name":"Transport Jihen","phone":"+21612345678","city":"Tunis","zones":"Tunis",
                 "vehicle":"Camionnette","capacity":5,"baseRate":40,"availability":"Lundi","helperIncluded":false}
                """;
        send("/profils", student, profile).andExpect(status().isForbidden());
        String transporterId = id(send("/profils", landlord, profile).andExpect(status().isCreated()));
        mvc.perform(get("/api/transports/mon-profil").header("Authorization", landlord))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(transporterId));
        mvc.perform(get("/api/transports/mon-profil").header("Authorization", carrier))
                .andExpect(status().isNoContent());

        LocalDate date = LocalDate.now().plusDays(2);
        String move = """
                {"fromCity":"Tunis","toCity":"Sousse","date":"%s","volumeDescription":"Deux cartons"}
                """.formatted(date);
        send("/demandes", landlord, move).andExpect(status().isForbidden());
        String requestId = id(send("/demandes", student, move).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN")));
        mvc.perform(get("/api/transports/demandes").header("Authorization", anotherStudent))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());

        String offerUrl = "/demandes/" + requestId + "/offres";
        String quote = "{\"price\":75}";
        send(offerUrl, carrier, quote).andExpect(status().isForbidden());
        String offerId = id(send(offerUrl, landlord, quote).andExpect(status().isCreated())
                .andExpect(jsonPath("$.transporterId").value(transporterId)));
        setSlot(landlord, date, "09:00", true).andExpect(status().isNoContent());
        String selection = bookingInput(offerId, "09:00");
        send("/reservations", anotherStudent, selection).andExpect(status().isNotFound());
        String bookingId = id(send("/reservations", student, selection).andExpect(status().isCreated())
                .andExpect(jsonPath("$.fromCity").value("Tunis")));
        send("/reservations", student, selection).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(bookingId));
        mvc.perform(get("/api/transports/reservations").header("Authorization", landlord))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(bookingId))
                .andExpect(jsonPath("$[0].own").value(false));

        mvc.perform(delete("/api/transports/mon-profil").header("Authorization", landlord))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/transports/mon-profil").header("Authorization", landlord))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void editingAnOpenRequestRetainsItsTargetAndRequiresAQuoteForTheUpdatedDetails() throws Exception {
        String student = token("editing-student", "ROLE_USER");
        String anotherStudent = token("non-owner-student", "ROLE_USER");
        String carrier = token("quoting-carrier", "ROLE_USER", "ROLE_TRANSPORTEUR");
        String profile = """
                {"name":"Transport test","phone":"+21612345679","city":"Tunis","zones":"Tunis",
                 "vehicle":"Camionnette","capacity":5,"baseRate":45,"availability":"Chaque jour","helperIncluded":true}
                """;
        String transporterId = id(send("/profils", carrier, profile).andExpect(status().isCreated()));
        LocalDate date = LocalDate.now().plusDays(3);
        String initial = """
                {"fromCity":"Tunis","toCity":"Sousse","date":"%s","volumeDescription":"Deux cartons",
                 "budget":75,"transporterId":"%s"}
                """.formatted(date, transporterId);
        String requestId = id(send("/demandes", student, initial).andExpect(status().isCreated())
                .andExpect(jsonPath("$.revision").value(0)));
        String requestPath = "/demandes/" + requestId;
        String offerPath = requestPath + "/offres";
        String initialQuote = "{\"price\":70,\"requestRevision\":0}";
        String previousOffer = id(send(offerPath, carrier, initialQuote).andExpect(status().isCreated()));

        String sameDetails = initial.replace("\"budget\":75", "\"budget\":75.00");
        edit(requestPath, anotherStudent, sameDetails).andExpect(status().isNotFound());
        edit(requestPath, carrier, sameDetails).andExpect(status().isForbidden());
        edit(requestPath, student, sameDetails).andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(0));
        mvc.perform(get("/api/transports/offres").header("Authorization", student))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("PENDING"));

        String changed = """
                {"fromCity":"Ariana","toCity":"Sfax","date":"%s","volumeDescription":"Un bureau",
                 "budget":90,"notes":"Au premier étage","requestRevision":0}
                """.formatted(date);
        edit(requestPath, student, changed).andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.transporterId").value(transporterId))
                .andExpect(jsonPath("$.toCity").value("Sfax"));
        edit(requestPath, student, changed).andExpect(status().isConflict());
        mvc.perform(get("/api/transports/offres").header("Authorization", student))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("CLOSED"));
        send("/reservations", student, bookingInput(previousOffer, "09:00")).andExpect(status().isConflict());
        send(offerPath, carrier, initialQuote).andExpect(status().isConflict());

        String updatedQuote = "{\"price\":85,\"requestRevision\":1}";
        String updatedOffer = id(send(offerPath, carrier, updatedQuote).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING")));
        send(offerPath, carrier, updatedQuote).andExpect(status().isConflict());
        setSlot(carrier, date, "09:00", true).andExpect(status().isNoContent());
        send("/reservations", student, bookingInput(updatedOffer, "09:00")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.fromCity").value("Ariana"))
                .andExpect(jsonPath("$.toCity").value("Sfax"));
        edit(requestPath, student, changed.replace("\"requestRevision\":0", "\"requestRevision\":1"))
                .andExpect(status().isConflict());
    }

    @Test
    void aGeneralRequestSharesItsLocationAndPhotosWithTheChosenTransporterOnBooking() throws Exception {
        String student = token("attachments-general-student", "ROLE_USER");
        String carrier = token("attachments-general-carrier", "ROLE_USER", "ROLE_TRANSPORTEUR");
        String otherCarrier = token("attachments-other-carrier", "ROLE_USER", "ROLE_TRANSPORTEUR");
        send("/profils", carrier, ATTACHMENT_TEST_PROFILE).andExpect(status().isCreated());
        send("/profils", otherCarrier, ATTACHMENT_TEST_PROFILE).andExpect(status().isCreated());
        LocalDate date = LocalDate.now(ZoneId.of("Africa/Tunis")).plusDays(3);
        String location = "https://www.google.com/maps/search/?api=1&query=36.8065%2C10.1815";
        var move = json.createObjectNode().put("fromCity", "Tunis").put("toCity", "Sousse")
                .put("date", date.toString()).put("volumeDescription", "Cartons").put("googleMapsUrl", location);
        move.putArray("furniturePhotos").add(FURNITURE_PHOTO);

        String requestId = id(send("/demandes", student, move.toString()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.googleMapsUrl").value(location))
                .andExpect(jsonPath("$.furniturePhotos[0]").value(FURNITURE_PHOTO))
                .andExpect(jsonPath("$.furniturePhotosData").doesNotHaveJsonPath()));
        for (String viewer : List.of(carrier, otherCarrier)) {
            mvc.perform(get("/api/transports/demandes").header("Authorization", viewer))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].id").value(requestId))
                    .andExpect(jsonPath("$[0].googleMapsUrl").isEmpty())
                    .andExpect(jsonPath("$[0].furniturePhotos.length()").value(0));
        }

        String offerId = id(send("/demandes/" + requestId + "/offres", carrier, "{\"price\":75}")
                .andExpect(status().isCreated()));
        setSlot(carrier, date, "09:00", true).andExpect(status().isNoContent());
        String bookingId = id(send("/reservations", student, bookingInput(offerId, "09:00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.googleMapsUrl").value(location))
                .andExpect(jsonPath("$.furniturePhotos[0]").value(FURNITURE_PHOTO)));

        mvc.perform(get("/api/transports/reservations").header("Authorization", carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(bookingId))
                .andExpect(jsonPath("$[0].googleMapsUrl").value(location))
                .andExpect(jsonPath("$[0].furniturePhotos[0]").value(FURNITURE_PHOTO));
        mvc.perform(get("/api/transports/reservations").header("Authorization", otherCarrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void attachmentValidationAndEditsKeepTheQuoteAndReservationDetailsConsistent() throws Exception {
        String student = token("attachments-edits-student", "ROLE_USER");
        String carrier = token("attachments-edits-carrier", "ROLE_USER", "ROLE_TRANSPORTEUR");
        String transporterId = id(send("/profils", carrier, ATTACHMENT_TEST_PROFILE).andExpect(status().isCreated()));
        LocalDate date = LocalDate.now(ZoneId.of("Africa/Tunis")).plusDays(3);
        String location = "https://maps.app.goo.gl/TestPickupLink";
        var move = json.createObjectNode().put("fromCity", "Tunis").put("toCity", "Sousse")
                .put("date", date.toString()).put("volumeDescription", "Cartons").put("transporterId", transporterId);
        send("/demandes", student, move.deepCopy().put("googleMapsUrl", "https://maps.google.com.example.com/maps").toString())
                .andExpect(status().isBadRequest());
        var invalidPhoto = move.deepCopy();
        invalidPhoto.putArray("furniturePhotos").add("data:image/png;base64,SGVsbG8=");
        send("/demandes", student, invalidPhoto.toString()).andExpect(status().isBadRequest());
        var tooManyPhotos = move.deepCopy();
        tooManyPhotos.set("furniturePhotos", json.valueToTree(java.util.Collections.nCopies(5, FURNITURE_PHOTO)));
        send("/demandes", student, tooManyPhotos.toString()).andExpect(status().isBadRequest());

        var withAttachments = move.deepCopy().put("googleMapsUrl", location);
        withAttachments.putArray("furniturePhotos").add(FURNITURE_PHOTO);
        String requestId = id(send("/demandes", student, withAttachments.toString()).andExpect(status().isCreated()));
        String path = "/demandes/" + requestId;
        mvc.perform(get("/api/transports/demandes").header("Authorization", carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].googleMapsUrl").value(location))
                .andExpect(jsonPath("$[0].furniturePhotos[0]").value(FURNITURE_PHOTO));
        String originalOffer = id(send(path + "/offres", carrier, "{\"price\":75,\"requestRevision\":0}")
                .andExpect(status().isCreated()));
        edit(path, student, move.toString()).andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(0))
                .andExpect(jsonPath("$.googleMapsUrl").value(location))
                .andExpect(jsonPath("$.furniturePhotos[0]").value(FURNITURE_PHOTO));

        var clear = move.deepCopy().put("googleMapsUrl", "");
        clear.putArray("furniturePhotos");
        edit(path, student, clear.toString()).andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1)).andExpect(jsonPath("$.googleMapsUrl").isEmpty())
                .andExpect(jsonPath("$.furniturePhotos.length()").value(0));
        send("/reservations", student, bookingInput(originalOffer, "09:00")).andExpect(status().isConflict());

        String offerId = id(send(path + "/offres", carrier, "{\"price\":75,\"requestRevision\":1}")
                .andExpect(status().isCreated()));
        setSlot(carrier, date, "09:00", true).andExpect(status().isNoContent());
        setSlot(carrier, date, "10:00", true).andExpect(status().isNoContent());
        var accept = json.createObjectNode().put("offerId", offerId).put("time", "09:00").put("googleMapsUrl", location);
        accept.putArray("furniturePhotos").add(FURNITURE_PHOTO);
        String bookingId = id(send("/reservations", student, accept.toString()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.googleMapsUrl").value(location))
                .andExpect(jsonPath("$.furniturePhotos[0]").value(FURNITURE_PHOTO)));
        send("/reservations", student, accept.toString()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(bookingId));
        send("/reservations", student, withAttachments.put("time", "10:00").toString())
                .andExpect(status().isCreated()).andExpect(jsonPath("$.googleMapsUrl").value(location))
                .andExpect(jsonPath("$.furniturePhotos[0]").value(FURNITURE_PHOTO));
    }

    @Test
    void orderWritesRejectUnicodeBlankMoveFields() throws Exception {
        String student = token("blank-order-student", "ROLE_USER");
        String carrier = token("blank-order-carrier", "ROLE_USER", "ROLE_TRANSPORTEUR");
        String transporterId = id(send("/profils", carrier, """
                {"name":"Transport saisie","phone":"+21612345679","city":"Tunis","zones":"Tunis",
                 "vehicle":"Camionnette","capacity":5,"baseRate":45,"availability":"Chaque jour","helperIncluded":true}
                """).andExpect(status().isCreated()));
        LocalDate date = LocalDate.now().plusDays(3);
        setSlot(carrier, date, "09:00", true).andExpect(status().isNoContent());
        var move = json.createObjectNode().put("transporterId", transporterId)
                .put("fromCity", "Tunis").put("toCity", "Sousse").put("volumeDescription", "Cartons")
                .put("date", date.toString()).put("time", "09:00").put("notes", "\u00a0\u202f");

        send("/demandes", student, move.deepCopy().put("fromCity", "\u00a0").toString())
                .andExpect(status().isBadRequest());
        String requestId = id(send("/demandes", student, move.toString()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.notes").isEmpty()));
        edit("/demandes/" + requestId, student, move.deepCopy().put("toCity", "\u202f").toString())
                .andExpect(status().isBadRequest());
        send("/reservations", student, move.deepCopy().put("volumeDescription", "\u00a0\u202f").toString())
                .andExpect(status().isBadRequest());
        send("/reservations", student, move.toString()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.notes").isEmpty());
    }

    @Test
    @Transactional
    void publicRequestVisibilityUsesTheTunisDateRegardlessOfTheDatabaseTimeZone() throws Exception {
        String student = token("business-date-student", "ROLE_USER");
        String carrier = token("business-date-carrier", "ROLE_USER", "ROLE_TRANSPORTEUR");
        send("/profils", carrier, """
                {"name":"Transport Tunis","phone":"+21612345679","city":"Tunis","zones":"Tunis",
                 "vehicle":"Camionnette","capacity":5,"baseRate":45,"availability":"Chaque jour","helperIncluded":true}
                """).andExpect(status().isCreated());
        LocalDate today = LocalDate.now(ZoneId.of("Africa/Tunis"));
        String move = """
                {"fromCity":"Tunis","toCity":"Sousse","date":"%s","volumeDescription":"Deux cartons"}
                """.formatted(today);
        String currentRequest = id(send("/demandes", student, move).andExpect(status().isCreated()));
        String expiredRequest = id(send("/demandes", student, move).andExpect(status().isCreated()));
        jdbc.sql("UPDATE transport_requests SET trip_date = :date WHERE id = :id")
                .param("date", today.minusDays(1)).param("id", UUID.fromString(expiredRequest)).update();

        try {
            for (String changeZone : List.of("SET TIME ZONE '+14:00'", "SET TIME ZONE '-12:00'")) {
                jdbc.sql(changeZone).update();
                mvc.perform(get("/api/transports/demandes").header("Authorization", carrier))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(currentRequest)).isNotEmpty())
                        .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(expiredRequest)).isEmpty());
                openChat(carrier, "request", currentRequest).andExpect(status().isOk());
                openChat(carrier, "request", expiredRequest).andExpect(status().isNotFound());
            }
        } finally {
            jdbc.sql("SET TIME ZONE LOCAL").update();
        }
    }

    @Test
    void submittingAnUnchangedRequestKeepsItsRevisionWhenThePreferredSlotIsWithdrawn() throws Exception {
        String student = token("same-request-student", "ROLE_USER");
        String carrier = token("same-request-carrier", "ROLE_USER", "ROLE_TRANSPORTEUR");
        String transporterId = id(send("/profils", carrier, """
                {"name":"Transport révision","phone":"+21612345679","city":"Tunis","zones":"Tunis",
                 "vehicle":"Camionnette","capacity":5,"baseRate":45,"availability":"Chaque jour","helperIncluded":true}
                """).andExpect(status().isCreated()));
        LocalDate date = LocalDate.now().plusDays(3);
        setSlot(carrier, date, "09:00", true).andExpect(status().isNoContent());
        String move = """
                {"fromCity":"Tunis","toCity":"Sousse","date":"%s","time":"09:00",
                 "volumeDescription":"Deux cartons","transporterId":"%s","requestRevision":0}
                """.formatted(date, transporterId);
        String requestId = id(send("/demandes", student, move).andExpect(status().isCreated()));
        send("/demandes/" + requestId + "/offres", carrier, "{\"price\":75,\"requestRevision\":0}")
                .andExpect(status().isCreated());
        setSlot(carrier, date, "09:00", false).andExpect(status().isNoContent());

        edit("/demandes/" + requestId, student, move).andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(0))
                .andExpect(jsonPath("$.time").value("09:00"));
        mvc.perform(get("/api/transports/offres").header("Authorization", student))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("PENDING"));
        edit("/demandes/" + requestId, student, move.replace("Deux cartons", "Trois cartons"))
                .andExpect(status().isConflict());
    }

    @Test
    void deletingAnOpenRequestRemovesItAndItsPendingOffers() throws Exception {
        String student = token("deleting-student", "ROLE_USER");
        String anotherStudent = token("other-student", "ROLE_USER");
        String carrier = token("deleting-carrier", "ROLE_USER", "ROLE_TRANSPORTEUR");
        send("/profils", carrier, """
                {"name":"Transport suppression","phone":"+21612345679","city":"Tunis","zones":"Tunis",
                 "vehicle":"Camionnette","capacity":5,"baseRate":45,"availability":"Chaque jour","helperIncluded":true}
                """).andExpect(status().isCreated());
        LocalDate date = LocalDate.now().plusDays(5);
        String requestBody = """
                {"fromCity":"Tunis","toCity":"Ariana","date":"%s","volumeDescription":"Cartons",
                 "budget":50}
                """.formatted(date);
        String requestId = id(send("/demandes", student, requestBody).andExpect(status().isCreated()));
        String requestPath = "/demandes/" + requestId;
        send(requestPath + "/offres", carrier, "{\"price\":50}").andExpect(status().isCreated());

        mvc.perform(delete("/api/transports" + requestPath).header("Authorization", anotherStudent))
                .andExpect(status().isNotFound());

        mvc.perform(delete("/api/transports" + requestPath).header("Authorization", student))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/transports/demandes").header("Authorization", student))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/transports/offres").header("Authorization", carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());

        mvc.perform(delete("/api/transports" + requestPath).header("Authorization", student))
                .andExpect(status().isNotFound());
    }

    @Test
    void reservationParticipantsCanCancelAndRetainTheirBookingAndChat() throws Exception {
        String student = token("cancel-student", "ROLE_USER");
        String transporter = token("cancel-transporter", "ROLE_USER", "ROLE_TRANSPORTEUR");
        String outsider = token("cancel-outsider", "ROLE_USER");
        String transporterId = id(send("/profils", transporter, """
                {"name":"Transport réservations","phone":"+21612345678","city":"Tunis","zones":"Tunis",
                 "vehicle":"Camionnette","capacity":5,"baseRate":40,"availability":"Lundi","helperIncluded":false}
                """).andExpect(status().isCreated()));
        LocalDate date = LocalDate.now().plusDays(2);
        var move = json.createObjectNode().put("transporterId", transporterId)
                .put("fromCity", "Tunis").put("toCity", "Sousse")
                .put("date", date.toString()).put("volumeDescription", "Cartons");
        String requestId = id(send("/demandes", student, move.toString()).andExpect(status().isCreated()));
        String offerId = id(send("/demandes/" + requestId + "/offres", transporter, "{\"price\":75}")
                .andExpect(status().isCreated()));
        setSlot(transporter, date, "09:00", true).andExpect(status().isNoContent());
        setSlot(transporter, date, "10:00", true).andExpect(status().isNoContent());
        String accept = bookingInput(offerId, "09:00");
        String bookedQuote = id(send("/reservations", student, accept).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("BOOKED")));
        String directBooking = id(send("/reservations", student, move.put("time", "10:00").toString())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("BOOKED")));
        String chatId = id(openChat(student, "reservation", bookedQuote).andExpect(status().isOk()));

        String cancelQuote = "/api/transports/reservations/" + bookedQuote + "/annulation";
        mvc.perform(patch(cancelQuote)).andExpect(status().isUnauthorized());
        mvc.perform(patch(cancelQuote).header("Authorization", outsider)).andExpect(status().isNotFound());
        mvc.perform(patch(cancelQuote).header("Authorization", transporter)).andExpect(status().isNoContent());
        mvc.perform(patch(cancelQuote).header("Authorization", student)).andExpect(status().isNoContent());
        mvc.perform(patch("/api/transports/reservations/" + directBooking + "/annulation")
                .header("Authorization", student)).andExpect(status().isNoContent());

        for (String participant : List.of(student, transporter)) {
            mvc.perform(get("/api/transports/reservations").header("Authorization", participant))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].status").value("CANCELLED"))
                    .andExpect(jsonPath("$[1].status").value("CANCELLED"));
        }
        mvc.perform(get("/api/transports/demandes").header("Authorization", student))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("BOOKED"));
        send("/reservations", student, accept).andExpect(status().isConflict());
        openChat(transporter, "reservation", bookedQuote).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(chatId));
    }

    @Test
    void schedulePublishesOnlyFreeSlotsAndProtectsBookedHours() throws Exception {
        String transporter = token("schedule-transporter", "ROLE_USER", "ROLE_TRANSPORTEUR");
        String student = token("schedule-student", "ROLE_USER");
        String otherStudent = token("schedule-other-student", "ROLE_USER");
        String transporterId = id(send("/profils", transporter, """
                {"name":"Transport planning","phone":"+21612345678","city":"Tunis","zones":"Tunis",
                 "vehicle":"Camionnette","capacity":5,"baseRate":40,"availability":"Lundi","helperIncluded":false}
                """).andExpect(status().isCreated()));
        LocalDate date = LocalDate.now().plusDays(6);
        String period = "?from=%s&to=%s".formatted(date, date);
        String publicSlots = "/api/transports/profils/" + transporterId + "/creneaux" + period;
        String ownSchedule = "/api/transports/mon-planning" + period;
        mvc.perform(get(publicSlots)).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get(ownSchedule)).andExpect(status().isUnauthorized());
        mvc.perform(get(ownSchedule).header("Authorization", student)).andExpect(status().isNotFound());
        mvc.perform(get("/api/transports/mon-planning?from=%s&to=%s".formatted(date, date.plusDays(31)))
                .header("Authorization", transporter)).andExpect(status().isBadRequest());
        setSlot(student, date, "09:00", true).andExpect(status().isNotFound());
        setSlot(transporter, date, "09:30", true).andExpect(status().isBadRequest());
        setSlot(transporter, date, "24:00", true).andExpect(status().isBadRequest());
        setSlot(transporter, date.minusDays(10), "09:00", true).andExpect(status().isConflict());
        setSlot(transporter, date, "09:00", true).andExpect(status().isNoContent());
        setSlot(transporter, date, "09:00", true).andExpect(status().isNoContent());
        setSlot(transporter, date, "11:00", true).andExpect(status().isNoContent());
        setSlot(transporter, date, "12:00", true).andExpect(status().isNoContent());
        setSlot(transporter, date, "12:00", false).andExpect(status().isNoContent());
        setSlot(transporter, date, "12:00", false).andExpect(status().isNoContent());
        mvc.perform(get(publicSlots)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].date").value(date.toString()))
                .andExpect(jsonPath("$[0].time").value("09:00"))
                .andExpect(jsonPath("$[1].time").value("11:00"));

        var move = json.createObjectNode().put("transporterId", transporterId)
                .put("date", date.toString()).put("time", "08:00")
                .put("fromCity", "Tunis").put("toCity", "Sousse").put("volumeDescription", "Cartons");
        send("/demandes", student, move.toString()).andExpect(status().isConflict());
        String requestId = id(send("/demandes", student, move.put("time", "09:00").toString())
                .andExpect(status().isCreated()).andExpect(jsonPath("$.time").value("09:00")));
        edit("/demandes/" + requestId, student, move.put("time", "11:00").toString())
                .andExpect(status().isOk()).andExpect(jsonPath("$.time").value("11:00"))
                .andExpect(jsonPath("$.revision").value(1));
        String offerId = id(send("/demandes/" + requestId + "/offres", transporter, "{\"price\":75}")
                .andExpect(status().isCreated()));
        send("/reservations", student, "{\"offerId\":\"" + offerId + "\"}").andExpect(status().isBadRequest());
        send("/reservations", student, bookingInput(offerId, "08:00")).andExpect(status().isConflict());
        String bookingId = id(send("/reservations", student, bookingInput(offerId, "09:00"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.time").value("09:00")));
        send("/reservations", student, bookingInput(offerId, "11:00")).andExpect(status().isConflict());
        String directBooking = move.put("time", "09:00").toString();
        send("/reservations", otherStudent, directBooking).andExpect(status().isConflict());
        setSlot(transporter, date, "09:00", false).andExpect(status().isConflict());
        mvc.perform(get(publicSlots)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].time").value("11:00"));
        mvc.perform(get(ownSchedule).header("Authorization", transporter)).andExpect(status().isOk())
                .andExpect(jsonPath("$.slots.length()").value(2))
                .andExpect(jsonPath("$.reservations[0].id").value(bookingId))
                .andExpect(jsonPath("$.reservations[0].time").value("09:00"));

        mvc.perform(patch("/api/transports/reservations/" + bookingId + "/annulation").header("Authorization", student))
                .andExpect(status().isNoContent());
        mvc.perform(get(publicSlots)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        String legacyId = id(send("/reservations", otherStudent, directBooking).andExpect(status().isCreated()));
        jdbc.sql("UPDATE transport_bookings SET trip_time = NULL WHERE id = :id")
                .param("id", UUID.fromString(legacyId)).update();
        mvc.perform(get(publicSlots)).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        setSlot(transporter, date, "12:00", true).andExpect(status().isConflict());
        mvc.perform(get(ownSchedule).header("Authorization", transporter)).andExpect(status().isOk())
                .andExpect(jsonPath("$.reservations.length()").value(1))
                .andExpect(jsonPath("$.reservations[0].id").value(legacyId))
                .andExpect(jsonPath("$.reservations[0].time").isEmpty());
        mvc.perform(delete("/api/transports/mon-profil").header("Authorization", transporter))
                .andExpect(status().isNoContent());
        mvc.perform(get(publicSlots)).andExpect(status().isNotFound());
        mvc.perform(get(ownSchedule).header("Authorization", transporter)).andExpect(status().isOk());
    }

    @Test
    void conversationsReuseTheSamePairAndOnlyAllowParticipantsToExchangeMessages() throws Exception {
        String student = token("chat-student", "ROLE_USER");
        String transporter = token("chat-transporter", "ROLE_USER", "ROLE_TRANSPORTEUR");
        String otherTransporter = token("chat-other-transporter", "ROLE_USER", "ROLE_TRANSPORTEUR");
        String otherStudent = token("chat-other-student", "ROLE_USER");
        String profile = """
                {"name":"Transport chat","phone":"+21612345678","city":"Tunis","zones":"Tunis",
                 "vehicle":"Camionnette","capacity":5,"baseRate":40,"availability":"Lundi","helperIncluded":false}
                """;
        String transporterId = id(send("/profils", transporter, profile).andExpect(status().isCreated()));
        send("/profils", otherTransporter, profile.replace("Transport chat", "Autre transporteur"))
                .andExpect(status().isCreated());

        LocalDate date = LocalDate.now().plusDays(2);
        var move = json.createObjectNode()
                .put("fromCity", "Tunis").put("toCity", "Sousse")
                .put("date", date.toString()).put("volumeDescription", "Deux cartons");
        String requestId = id(send("/demandes", student, move.deepCopy().put("transporterId", transporterId).toString())
                .andExpect(status().isCreated()));
        String publicRequestId = id(send("/demandes", student, move.toString()).andExpect(status().isCreated()));
        String quoteId = id(send("/demandes/" + requestId + "/offres", transporter, "{\"price\":75}")
                .andExpect(status().isCreated()));
        setSlot(transporter, date, "09:00", true).andExpect(status().isNoContent());
        String bookingId = id(send("/reservations", student, bookingInput(quoteId, "09:00"))
                .andExpect(status().isCreated()));

        mvc.perform(get("/api/transports/conversations")).andExpect(status().isUnauthorized());
        openChat(transporter, "transporter", transporterId).andExpect(status().isForbidden());
        openChat(otherTransporter, "request", requestId).andExpect(status().isNotFound());
        openChat(otherStudent, "quote", quoteId).andExpect(status().isNotFound());
        openChat(otherTransporter, "reservation", bookingId).andExpect(status().isNotFound());
        openChat(student, "request", publicRequestId).andExpect(status().isNotFound());
        openChat(otherTransporter, "request", publicRequestId).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Étudiant"));

        String chatId = id(openChat(student, "transporter", transporterId).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Transport chat"))
                .andExpect(jsonPath("$.lastMessage").isEmpty()));
        openChat(transporter, "request", requestId).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(chatId)).andExpect(jsonPath("$.name").value("Étudiant"));
        openChat(student, "quote", quoteId).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(chatId));
        openChat(transporter, "reservation", bookingId).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(chatId));

        String messages = "/conversations/" + chatId + "/messages";
        mvc.perform(get("/api/transports" + messages).header("Authorization", otherStudent))
                .andExpect(status().isNotFound());
        send(messages, otherTransporter, "{\"text\":\"Non autorisé\"}").andExpect(status().isNotFound());
        send(messages, student, "{\"text\":\"   \"}").andExpect(status().isBadRequest());
        send(messages, student, "{\"text\":\"\\u2003\"}").andExpect(status().isBadRequest());
        send(messages, student, "{\"text\":\"\\u00a0\"}").andExpect(status().isBadRequest());
        send(messages, student, "{\"text\":\" \\u00a0Bonjour !\\u2003 \"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.mine").value(true)).andExpect(jsonPath("$.text").value("Bonjour !"))
                .andExpect(jsonPath("$.createdAt").isString());
        send(messages, transporter, "{\"text\":\"Disponible demain.\"}").andExpect(status().isCreated());

        mvc.perform(get("/api/transports" + messages).header("Authorization", transporter))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].mine").value(false)).andExpect(jsonPath("$[1].mine").value(true));
        mvc.perform(get("/api/transports/conversations").header("Authorization", student))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(chatId))
                .andExpect(jsonPath("$[0].lastMessage").value("Disponible demain."))
                .andExpect(jsonPath("$[0].lastAt").isString());
        mvc.perform(get("/api/transports/conversations").header("Authorization", otherStudent))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());

        mvc.perform(delete("/api/transports/mon-profil").header("Authorization", transporter))
                .andExpect(status().isNoContent());
        openChat(student, "transporter", transporterId).andExpect(status().isNotFound());
        openChat(student, "reservation", bookingId).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(chatId));
    }

    @Test
    void anyAuthenticatedCustomerCanContactAnotherTransporterAndReceiveTheirReply() throws Exception {
        String buyer = token("transport-contact-owner", "ROLE_PROPRIETAIRE");
        String carrier = token("transport-contact-carrier", "ROLE_TRANSPORTEUR");
        send("/profils", buyer, ATTACHMENT_TEST_PROFILE).andExpect(status().isCreated());
        String carrierId = id(send("/profils", carrier, ATTACHMENT_TEST_PROFILE).andExpect(status().isCreated()));

        String chatId = id(openChat(buyer, "transporter", carrierId).andExpect(status().isOk()));
        String messages = "/conversations/" + chatId + "/messages";
        send(messages, buyer, "{\"text\":\"Le camion est-il disponible demain ?\"}").andExpect(status().isCreated());
        mvc.perform(get("/api/transports/conversations").header("Authorization", carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(chatId))
                .andExpect(jsonPath("$[0].lastMessage").value("Le camion est-il disponible demain ?"));
        send(messages, carrier, "{\"text\":\"Oui, le matin.\"}").andExpect(status().isCreated());
        mvc.perform(get("/api/transports" + messages).header("Authorization", buyer))
                .andExpect(status().isOk()).andExpect(jsonPath("$[1].text").value("Oui, le matin."))
                .andExpect(jsonPath("$[1].mine").value(false));
    }

    @Test
    void marksOnlyIncomingMessagesThroughTheDisplayedMessageForEachParticipant() throws Exception {
        String client = token("unread-client", "ROLE_USER");
        String carrier = token("unread-carrier", "ROLE_TRANSPORTEUR");
        String other = token("unread-other", "ROLE_USER");
        String profileId = id(send("/profils", carrier, ATTACHMENT_TEST_PROFILE).andExpect(status().isCreated()));
        String chatId = id(openChat(client, "transporter", profileId).andExpect(status().isOk()));
        String chat = "/conversations/" + chatId;
        String inbox = "/api/transports/conversations";
        String unread = inbox + "/non-lus";

        String first = id(send(chat + "/messages", client, "{\"text\":\"Premier message\"}").andExpect(status().isCreated()));
        mvc.perform(get("/api/transports" + chat + "/messages").header("Authorization", carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(first));
        String newer = id(send(chat + "/messages", client, "{\"text\":\"Message suivant\"}").andExpect(status().isCreated()));
        send(chat + "/messages", carrier, "{\"text\":\"Réponse\"}").andExpect(status().isCreated());
        mvc.perform(get(unread)).andExpect(status().isUnauthorized());
        mvc.perform(get(unread).header("Authorization", carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(2));
        mvc.perform(get(unread).header("Authorization", client))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
        mvc.perform(get(unread).header("Authorization", other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(0));

        String readFirst = json.createObjectNode().put("messageId", first).toString();
        edit(chat + "/lecture", other, readFirst).andExpect(status().isNotFound());
        edit(chat + "/lecture", carrier, readFirst).andExpect(status().isNoContent());
        mvc.perform(get(inbox).header("Authorization", carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(chatId))
                .andExpect(jsonPath("$[0].unread").value(1));
        mvc.perform(get(unread).header("Authorization", carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));

        String otherChat = id(openChat(other, "transporter", profileId).andExpect(status().isOk()));
        String foreignMessage = id(send("/conversations/" + otherChat + "/messages", carrier,
                "{\"text\":\"Autre conversation\"}").andExpect(status().isCreated()));
        edit(chat + "/lecture", carrier, json.createObjectNode().put("messageId", foreignMessage).toString())
                .andExpect(status().isNotFound());

        edit(chat + "/lecture", carrier, json.createObjectNode().put("messageId", newer).toString())
                .andExpect(status().isNoContent());
        edit(chat + "/lecture", carrier, readFirst).andExpect(status().isNoContent());
        mvc.perform(get(unread).header("Authorization", carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(0));
        mvc.perform(get(unread).header("Authorization", client))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void cashCheckoutUsesServerRateAndCanBeRetriedByANonStudent() throws Exception {
        String carrier = token("cash-checkout-carrier", "ROLE_TRANSPORTEUR");
        String customer = token("cash-checkout-owner", "ROLE_PROPRIETAIRE");
        mvc.perform(get("/api/transports/notifications")).andExpect(status().isUnauthorized());
        String carrierId = id(send("/profils", carrier, ATTACHMENT_TEST_PROFILE).andExpect(status().isCreated()));
        LocalDate date = LocalDate.now(ZoneId.of("Africa/Tunis")).plusDays(15);
        setSlot(carrier, date, "09:00", true).andExpect(status().isNoContent());

        UUID checkout = UUID.randomUUID();
        var payload = json.createObjectNode().put("checkoutId", checkout.toString()).put("method", "CASH")
                .put("transporterId", carrierId).put("fromCity", "Tunis").put("toCity", "Ariana")
                .put("date", date.toString()).put("time", "09:00").put("volumeDescription", "Une table")
                .put("expectedAmount", 39);
        send("/paiements", customer, payload.toString()).andExpect(status().isConflict());
        payload.put("expectedAmount", 40);
        send("/paiements", carrier, payload.toString()).andExpect(status().isForbidden());
        send("/paiements", customer, payload.toString()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(checkout.toString())).andExpect(jsonPath("$.status").value("CASH_DUE"))
                .andExpect(jsonPath("$.amount").value(40)).andExpect(jsonPath("$.currency").value("TND"));
        send("/paiements", customer, payload.toString()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CASH_DUE"));
        mvc.perform(get("/api/transports/paiements/" + checkout).header("Authorization", carrier))
                .andExpect(status().isNotFound());
        var carrierBookings = mvc.perform(get("/api/transports/reservations").header("Authorization", carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].paymentMethod").value("CASH"))
                .andExpect(jsonPath("$[0].paymentStatus").value("CASH_DUE")).andExpect(jsonPath("$[0].amount").value(40));
        String bookingId = json.readTree(carrierBookings.andReturn().getResponse().getContentAsString()).get(0).get("id").asText();
        var inbox = notifications(carrier).andExpect(jsonPath("$.unreadCount").value(1))
                .andExpect(jsonPath("$.notifications.length()").value(1))
                .andExpect(jsonPath("$.notifications[0].type").value("NEW_BOOKING"))
                .andExpect(jsonPath("$.notifications[0].targetId").value(bookingId))
                .andExpect(jsonPath("$.notifications[0].read").value(false));
        String notificationId = json.readTree(inbox.andReturn().getResponse().getContentAsString())
                .get("notifications").get(0).get("id").asText();
        notifications(customer).andExpect(jsonPath("$.notifications").isEmpty());
        String readPath = "/api/transports/notifications/" + notificationId + "/lecture";
        mvc.perform(put(readPath).header("Authorization", customer)).andExpect(status().isNotFound());
        mvc.perform(put(readPath).header("Authorization", carrier)).andExpect(status().isNoContent());
        mvc.perform(put(readPath).header("Authorization", carrier)).andExpect(status().isNoContent());
        notifications(carrier).andExpect(jsonPath("$.unreadCount").value(0))
                .andExpect(jsonPath("$.notifications[0].read").value(true));
    }

    @Test
    void stripeCheckoutHoldsTheSlotAndExposesOnlyAConfirmedPaymentToCarrier() throws Exception {
        String carrier = token("stripe-checkout-carrier", "ROLE_TRANSPORTEUR");
        String customer = token("stripe-checkout-client", "ROLE_USER");
        String other = token("stripe-checkout-other", "ROLE_USER");
        String carrierId = id(send("/profils", carrier, ATTACHMENT_TEST_PROFILE).andExpect(status().isCreated()));
        LocalDate date = LocalDate.now(ZoneId.of("Africa/Tunis")).plusDays(16);
        setSlot(carrier, date, "10:00", true).andExpect(status().isNoContent());
        var trip = json.createObjectNode().put("transporterId", carrierId)
                .put("fromCity", "Tunis").put("toCity", "Ariana").put("date", date.toString())
                .put("volumeDescription", "Deux chaises");
        String requestId = id(send("/demandes", customer, trip.toString()).andExpect(status().isCreated()));
        String offerId = id(send("/demandes/" + requestId + "/offres", carrier, "{\"price\":50}")
                .andExpect(status().isCreated()));
        notifications(customer).andExpect(jsonPath("$.unreadCount").value(1))
                .andExpect(jsonPath("$.notifications[0].type").value("NEW_QUOTE"))
                .andExpect(jsonPath("$.notifications[0].targetId").value(requestId))
                .andExpect(jsonPath("$.notifications[0].actorName").value("Transport réservations"));
        notifications(other).andExpect(jsonPath("$.notifications").isEmpty());

        UUID checkout = UUID.randomUUID();
        String start = json.createObjectNode().put("offerId", offerId).put("time", "10:00")
                .put("checkoutId", checkout.toString()).put("method", "STRIPE").put("expectedAmount", 50).toString();
        String confirmation = "/paiements/" + checkout + "/confirmation";
        String stripeId = "pi_transportTest";
        String clientSecret = stripeId + "_secret_card";
        var pending = new PaymentIntent(stripeId, clientSecret, "requires_payment_method", 1500, "eur", false, 0, false);
        var declined = new PaymentIntent(stripeId, clientSecret, "requires_payment_method", 1500, "eur", false, 0, true);
        var mismatched = new PaymentIntent(stripeId, clientSecret, "succeeded", 1600, "eur", false, 1600, false);
        var succeeded = new PaymentIntent(stripeId, clientSecret, "succeeded", 1500, "eur", false, 1500, false);
        when(stripePayments.create(eq(1500L), eq("eur"), anyString())).thenReturn(pending);
        when(stripePayments.retrieve(stripeId)).thenReturn(declined, mismatched, succeeded);

        send("/paiements", customer, start).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING")).andExpect(jsonPath("$.stripeAmount").value(15))
                .andExpect(jsonPath("$.clientSecret").value(clientSecret));
        send("/reservations", other, trip.deepCopy().put("time", "10:00").toString()).andExpect(status().isConflict());
        mvc.perform(delete("/api/transports/demandes/" + requestId).header("Authorization", customer))
                .andExpect(status().isConflict());
        send(confirmation, customer, "{}").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("FAILED"));
        send(confirmation, customer, "{}").andExpect(status().isBadGateway());
        mvc.perform(get("/api/transports/reservations").header("Authorization", carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        notifications(carrier).andExpect(jsonPath("$.notifications").isEmpty());
        send(confirmation, customer, "{}").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.clientSecret").isEmpty());
        send(confirmation, customer, "{}").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID"));
        String bookingId = json.readTree(mvc.perform(get("/api/transports/reservations").header("Authorization", carrier))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                        .andExpect(jsonPath("$[0].paymentMethod").value("STRIPE"))
                        .andExpect(jsonPath("$[0].paymentStatus").value("PAID"))
                        .andExpect(jsonPath("$[0].amount").value(50))
                        .andReturn().getResponse().getContentAsString()).get(0).get("id").asText();
        mvc.perform(put("/api/transports/notifications/lecture").header("Authorization", customer))
                .andExpect(status().isNoContent());
        notifications(customer).andExpect(jsonPath("$.unreadCount").value(0))
                .andExpect(jsonPath("$.notifications[0].read").value(true));
        notifications(carrier).andExpect(jsonPath("$.unreadCount").value(1))
                .andExpect(jsonPath("$.notifications.length()").value(1))
                .andExpect(jsonPath("$.notifications[0].type").value("NEW_BOOKING"))
                .andExpect(jsonPath("$.notifications[0].targetId").value(bookingId));
        mvc.perform(patch("/api/transports/reservations/" + bookingId + "/annulation").header("Authorization", carrier))
                .andExpect(status().isConflict());
        verify(stripePayments).create(eq(1500L), eq("eur"), anyString());
    }

    private ResultActions notifications(String authorization) throws Exception {
        return mvc.perform(get("/api/transports/notifications").header("Authorization", authorization))
                .andExpect(status().isOk());
    }

    private ResultActions openChat(String authorization, String kind, String contextId) throws Exception {
        return send("/conversations", authorization, """
                {"kind":"%s","id":"%s"}
                """.formatted(kind, contextId));
    }

    private ResultActions setSlot(String authorization, LocalDate date, String time, boolean available) throws Exception {
        return edit("/mon-planning/creneaux", authorization, """
                {"date":"%s","time":"%s","available":%b}
                """.formatted(date, time, available));
    }

    private static String bookingInput(String offerId, String time) {
        return """
                {"offerId":"%s","time":"%s"}
                """.formatted(offerId, time);
    }

    private ResultActions send(String path, String authorization, String content) throws Exception {
        return mvc.perform(post("/api/transports" + path).header("Authorization", authorization)
                .contentType(MediaType.APPLICATION_JSON).content(content));
    }

    private ResultActions edit(String path, String authorization, String content) throws Exception {
        return mvc.perform(put("/api/transports" + path).header("Authorization", authorization)
                .contentType(MediaType.APPLICATION_JSON).content(content));
    }

    private String id(ResultActions response) throws Exception {
        return json.readTree(response.andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    private String token(String subject, String... roles) {
        Jwt jwt = Jwt.withTokenValue(subject).header("alg", "RS256").subject(subject)
                .claim("realm_access", Map.of("roles", List.of(roles))).build();
        when(jwtDecoder.decode(subject)).thenReturn(jwt);
        return "Bearer " + subject;
    }
}
