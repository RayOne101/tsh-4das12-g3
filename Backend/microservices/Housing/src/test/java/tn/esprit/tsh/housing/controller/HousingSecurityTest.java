package tn.esprit.tsh.housing.controller;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tn.esprit.tsh.housing.service.HousingService;
import java.util.UUID;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class HousingSecurityTest {
 @Autowired MockMvc mvc;
 @MockBean HousingService service;
 @Test void favoritesRequireAuthentication() throws Exception {mvc.perform(get("/api/logements/favoris")).andExpect(status().isUnauthorized());}
 @Test void normalUserCannotAccessModerationQueue() throws Exception {mvc.perform(get("/api/logements/moderation/en-attente").with(jwt().jwt(j->j.subject(UUID.randomUUID().toString())).authorities(new SimpleGrantedAuthority("ROLE_USER")))).andExpect(status().isForbidden());}
 @Test void adminCanAccessModerationQueue() throws Exception {mvc.perform(get("/api/logements/moderation/en-attente").with(jwt().jwt(j->j.subject(UUID.randomUUID().toString())).authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))).andExpect(status().isOk());}
 @Test void anonymousCannotCreateListing() throws Exception {mvc.perform(post("/api/logements").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());}
 @Test void invalidListingBodyReturnsBadRequest() throws Exception {mvc.perform(post("/api/logements").with(jwt().jwt(j->j.subject(UUID.randomUUID().toString()))).contentType(MediaType.APPLICATION_JSON).content("{}" )).andExpect(status().isBadRequest());}
}
