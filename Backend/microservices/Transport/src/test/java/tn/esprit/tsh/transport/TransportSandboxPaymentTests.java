package tn.esprit.tsh.transport;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tn.esprit.tsh.transport.integration.UserProfileClient;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:transport_sandbox_test;MODE=PostgreSQL",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "eureka.client.enabled=false",
        "transport.events.enabled=false",
        "transport.stripe.secret-key=",
        "transport.stripe.sandbox.enabled=true"
})
@AutoConfigureMockMvc
class TransportSandboxPaymentTests {

    private static final String PROFILE = """
            {"name":"Transport sandbox","phone":"+21612345678","city":"Tunis","zones":"Tunis",
             "vehicle":"Camionnette","capacity":5,"baseRate":40,"availability":"Lundi","helperIncluded":false}
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockBean
    private JwtDecoder jwtDecoder;

    @MockBean
    private UserProfileClient userProfiles;

    @Test
    void completesASandboxCardPaymentWithoutCallingStripe() throws Exception {
        String carrier = token("sandbox-carrier", "ROLE_TRANSPORTEUR");
        String customer = token("sandbox-customer", "ROLE_USER");
        String carrierId = id(send("/profils", carrier, PROFILE).andExpect(status().isCreated()));
        LocalDate date = LocalDate.now(ZoneId.of("Africa/Tunis")).plusDays(16);
        mvc.perform(put("/api/transports/mon-planning/creneaux").header("Authorization", carrier)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"%s\",\"time\":\"10:00\",\"available\":true}".formatted(date)))
                .andExpect(status().isNoContent());
        String requestId = id(send("/demandes", customer, """
                {"transporterId":"%s","fromCity":"Tunis","toCity":"Ariana","date":"%s",
                 "volumeDescription":"Deux chaises"}
                """.formatted(carrierId, date)).andExpect(status().isCreated()));
        String offerId = id(send("/demandes/" + requestId + "/offres", carrier, "{\"price\":50}")
                .andExpect(status().isCreated()));

        mvc.perform(get("/api/transports/paiements/config").header("Authorization", customer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mode").value("SANDBOX"));

        UUID checkout = UUID.randomUUID();
        String start = """
                {"offerId":"%s","time":"10:00","checkoutId":"%s","method":"STRIPE","expectedAmount":50}
                """.formatted(offerId, checkout);
        send("/paiements", customer, start).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.sandbox").value(true))
                .andExpect(jsonPath("$.stripeAmount").value(15))
                .andExpect(jsonPath("$.clientSecret").isNotEmpty());

        String confirmation = "/paiements/" + checkout + "/confirmation";
        send(confirmation, customer, "{\"cardNumber\":\"4000 0000 0000 0002\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("FAILED"));
        mvc.perform(get("/api/transports/reservations").header("Authorization", carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());

        send(confirmation, customer, "{\"cardNumber\":\"4242 4242 4242 4242\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID"));
        mvc.perform(get("/api/transports/reservations").header("Authorization", carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].paymentMethod").value("STRIPE"))
                .andExpect(jsonPath("$[0].paymentStatus").value("PAID"))
                .andExpect(jsonPath("$[0].amount").value(50));
    }

    @Test
    void cancelsAPendingSandboxCheckout() throws Exception {
        String carrier = token("sandbox-cancel-carrier", "ROLE_TRANSPORTEUR");
        String customer = token("sandbox-cancel-customer", "ROLE_USER");
        String carrierId = id(send("/profils", carrier, PROFILE).andExpect(status().isCreated()));
        LocalDate date = LocalDate.now(ZoneId.of("Africa/Tunis")).plusDays(17);
        mvc.perform(put("/api/transports/mon-planning/creneaux").header("Authorization", carrier)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"%s\",\"time\":\"11:00\",\"available\":true}".formatted(date)))
                .andExpect(status().isNoContent());

        UUID checkout = UUID.randomUUID();
        send("/paiements", customer, """
                {"transporterId":"%s","fromCity":"Tunis","toCity":"Ariana","date":"%s",
                 "time":"11:00","volumeDescription":"Une table","checkoutId":"%s",
                 "method":"STRIPE","expectedAmount":40}
                """.formatted(carrierId, date, checkout)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));

        mvc.perform(delete("/api/transports/paiements/" + checkout).header("Authorization", customer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(get("/api/transports/reservations").header("Authorization", carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
    }

    private ResultActions send(String path, String authorization, String content) throws Exception {
        return mvc.perform(post("/api/transports" + path).header("Authorization", authorization)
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
