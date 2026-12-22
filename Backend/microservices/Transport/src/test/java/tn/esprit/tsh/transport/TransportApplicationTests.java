package tn.esprit.tsh.transport;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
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

@SpringBootTest(properties = {
        "spring.datasource.url=${TRANSPORT_TEST_DB_URL:jdbc:h2:mem:transport_test;MODE=PostgreSQL}",
        "spring.datasource.username=${TRANSPORT_TEST_DB_USER:sa}",
        "spring.datasource.password=",
        "eureka.client.enabled=false"
})
@AutoConfigureMockMvc
class TransportApplicationTests {

    private static final String STATUS_URL = "/api/transports/status";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcClient jdbc;

    @MockBean
    private JwtDecoder jwtDecoder;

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
    void deletingAnOpenRequestRemovesItAndItsPendingOffers() throws Exception {
        String student = token("deleting-student", "ROLE_USER");
        String anotherStudent = token("other-student", "ROLE_USER");
        LocalDate date = LocalDate.now().plusDays(5);
        String requestBody = """
                {"fromCity":"Tunis","toCity":"Ariana","date":"%s","volumeDescription":"Cartons",
                 "budget":50}
                """.formatted(date);
        String requestId = id(send("/demandes", student, requestBody).andExpect(status().isCreated()));
        String requestPath = "/demandes/" + requestId;

        mvc.perform(delete("/api/transports" + requestPath).header("Authorization", anotherStudent))
                .andExpect(status().isNotFound());

        mvc.perform(delete("/api/transports" + requestPath).header("Authorization", student))
                .andExpect(status().isNoContent());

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
        send(messages, student, "{\"text\":\" Bonjour ! \"}").andExpect(status().isCreated())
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
