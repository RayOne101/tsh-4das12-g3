package tn.esprit.tsh.marketplace.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    private static final String SECURITY_SCHEME_NAME = "BearerAuth";

    @Bean
    public OpenAPI marketplaceOpenApi(@Value("${server.port:8768}") String port,
                                      @Value("${GATEWAY_PUBLIC_URL:http://localhost:8083}") String gatewayUrl) {
        return new OpenAPI()
                .info(new Info()
                        .title("Marketplace Microservice API")
                        .version("1.0.0")
                        .description("Marketplace de meubles d'occasion pour etudiants (Keycloak JWT, MinIO, OpenFeign, Kafka).")
                        .contact(new Contact().name("TSH")))
                .servers(List.of(
                        new Server().url(gatewayUrl).description("API Gateway (recommande)"),
                        new Server().url("http://localhost:" + port).description("Local direct (Marketplace)")))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME))
                .components(new Components().addSecuritySchemes(
                        SECURITY_SCHEME_NAME,
                        new SecurityScheme()
                                .name(SECURITY_SCHEME_NAME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Jeton JWT obtenu depuis Keycloak (realm tsh, client tsh-web)")));
    }
}
