package tn.esprit.tsh.user.service;

import java.net.URI;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.user.dto.InscriptionRequest;
import tn.esprit.tsh.user.entity.RoleType;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class KeycloakRegistrationTest {
    private final KeycloakAdminService admin = mock(KeycloakAdminService.class);
    private final RestClient.Builder builder = RestClient.builder().baseUrl("http://keycloak");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final InscriptionRequest owner = new InscriptionRequest("Test Owner", "owner@example.test",
            "00000000", "Example-123", InscriptionRequest.AccountType.OWNER);

    @Test
    void verifiesOwnerRoleBeforeEnablingAccount() {
        var registration = new KeycloakRegistration(builder.build(), admin, "tsh", "tsh-registration", "");
        when(admin.obtenirTokenAdmin()).thenReturn("test-token");
        String users = "http://keycloak/admin/realms/tsh/users";
        String user = users + "/" + UUID.randomUUID();
        String roles = user + "/role-mappings/realm";
        String ownerRole = "[{\"id\":\"role\",\"name\":\"ROLE_PROPRIETAIRE\"}]";
        server.expect(requestTo(users)).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-token"))
                .andExpect(jsonPath("$.enabled").value(false)).andRespond(withStatus(HttpStatus.CREATED).location(URI.create(user)));
        server.expect(requestTo(roles + "/available")).andRespond(withSuccess(ownerRole, MediaType.APPLICATION_JSON));
        server.expect(requestTo(roles)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$[0].name").value("ROLE_PROPRIETAIRE")).andRespond(withNoContent());
        server.expect(requestTo(roles + "/composite")).andRespond(withSuccess(ownerRole, MediaType.APPLICATION_JSON));
        server.expect(requestTo(user)).andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.enabled").value(true)).andRespond(withNoContent());
        registration.activate(registration.create(owner), RoleType.ROLE_PROPRIETAIRE);
        server.verify();
    }

    @Test
    void failedServiceAccountNeverRetriesAsAdmin() {
        var registration = new KeycloakRegistration(builder.build(), admin, "tsh", "tsh-registration", "test-only");
        server.expect(requestTo("http://keycloak/realms/tsh/protocol/openid-connect/token"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        assertThatThrownBy(() -> registration.create(owner)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(admin);
        server.verify();
    }
}
