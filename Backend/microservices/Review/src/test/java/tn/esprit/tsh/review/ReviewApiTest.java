package tn.esprit.tsh.review;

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
class ReviewApiTest {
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
    void moyenneEtModeration() throws Exception {
        String path = "/api/avis";
        String cible = UUID.randomUUID().toString();
        String avis = "{\"typeCible\":\"LOGEMENT\",\"cibleId\":\"" + cible + "\",\"note\":4,\"commentaire\":\"Calme\"}";
        api.perform(get(path)).andExpect(status().isUnauthorized());
        as(alice, post(path).content(avis.replace(":4,", ":6,"))).andExpect(status().isBadRequest());
        String avisId = id(as(alice, post(path).content(avis)).andExpect(status().isCreated()));
        as(alice, post(path).content(avis)).andExpect(status().isConflict());
        as(bob, post(path).content(avis.replace(":4,", ":2,"))).andExpect(status().isCreated());
        String liste = path + "?typeCible=LOGEMENT&cibleId=" + cible;
        as(alice, get(liste)).andExpect(jsonPath("$.moyenne").value(3.0));
        String mod = "/api/admin/avis/" + avisId;
        as(alice, delete(mod)).andExpect(status().isForbidden());
        api.perform(delete(mod).with(jwt().authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNoContent());
        as(bob, get(liste)).andExpect(jsonPath("$.moyenne").value(2.0));
    }

    @Test
    void reclamationPriveeEtTraitementAdmin() throws Exception {
        String path = "/api/reclamations";
        String demande = "{\"typeCible\":\"LOGEMENT\",\"cibleId\":\"" + UUID.randomUUID() + "\",\"motif\":\"Erreur\"}";
        String id = id(as(alice, post(path).content(demande)).andExpect(status().isCreated()));
        as(bob, get(path)).andExpect(jsonPath("$").isEmpty());
        String route = "/api/admin/reclamations/" + id + "/statut";
        String action = "{\"statut\":\"RESOLUE\"}";
        as(alice, patch(route).content(action)).andExpect(status().isForbidden());
        api.perform(patch(route).contentType("application/json").content(action)
                .with(jwt().authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
        as(alice, get(path)).andExpect(jsonPath("$[0].statut").value("RESOLUE"));
    }
}
