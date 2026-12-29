package tn.esprit.tsh.communication;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class CommunicationApiTest {
    @Autowired MockMvc api;
    @Autowired ObjectMapper json;
    final String alice = UUID.randomUUID().toString();
    final String bob = UUID.randomUUID().toString();

    ResultActions as(String subject, MockHttpServletRequestBuilder request) throws Exception {
        return api.perform(request.contentType("application/json").with(jwt().jwt(j -> j.subject(subject))));
    }

    String id(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).path("id").asText();
    }

    @Test
    void conversationEtNotificationPrivees() throws Exception {
        String path = "/api/conversations";
        api.perform(get(path)).andExpect(status().isUnauthorized());
        as(alice, post(path).content("{\"destinataireId\":\"" + alice + "\"}")).andExpect(status().isBadRequest());
        String conversation = id(as(alice, post(path).content("{\"destinataireId\":\"" + bob + "\"}"))
                .andExpect(status().isCreated()));
        String messages = path + "/" + conversation + "/messages";
        String tiers = UUID.randomUUID().toString();
        as(tiers, get(messages)).andExpect(status().isNotFound());
        as(tiers, post(messages).content("{\"contenu\":\"non\"}")).andExpect(status().isNotFound());
        as(alice, post(messages).content("{\"contenu\":\"Bonjour\"}")).andExpect(status().isCreated());
        as(bob, get(messages)).andExpect(jsonPath("$[0].auteurId").value(alice));
        as(bob, get(path)).andExpect(jsonPath("$[0].id").value(conversation));
        var notifications = as(bob, get("/api/notifications")).andExpect(jsonPath("$[0].lue").value(false));
        String notification = json.readTree(notifications.andReturn().getResponse().getContentAsString())
                .get(0).get("id").asText();
        String lu = "/api/notifications/" + notification + "/lu";
        as(alice, patch(lu)).andExpect(status().isNotFound());
        as(bob, patch(lu)).andExpect(status().isNoContent());
        as(bob, get("/api/notifications")).andExpect(jsonPath("$[0].lue").value(true));
    }
}
