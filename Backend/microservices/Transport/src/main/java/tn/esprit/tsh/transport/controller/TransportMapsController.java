package tn.esprit.tsh.transport.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/transports/cartes")
class TransportMapsController {

    private static final int MAX_REDIRECTS = 4;
    private static final Duration RESOLUTION_TIMEOUT = Duration.ofSeconds(5);
    private static final Set<Integer> REDIRECT_STATUSES = Set.of(301, 302, 303, 307, 308);

    private final HttpClient client;

    TransportMapsController() {
        this(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build());
    }

    TransportMapsController(HttpClient client) {
        this.client = client;
    }

    @PostMapping("/resolve")
    MapLink resolve(@Valid @RequestBody MapLink input) {
        URI link = TransportMapsUrl.require(input.url());
        long deadline = System.nanoTime() + RESOLUTION_TIMEOUT.toNanos();
        for (int redirects = 0; TransportMapsUrl.isShortLink(link); redirects++) {
            long remaining = deadline - System.nanoTime();
            if (redirects >= MAX_REDIRECTS || remaining <= 0) {
                throw resolutionFailed();
            }
            link = readRedirect(link, Duration.ofNanos(remaining));
        }
        return new MapLink(link.toString());
    }

    private URI readRedirect(URI link, Duration timeout) {
        try {
            HttpRequest request = HttpRequest.newBuilder(link).timeout(timeout).GET().build();
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            // Only the redirect is needed. Close the stream without downloading or returning its body.
            try (InputStream ignored = response.body()) {
                if (!REDIRECT_STATUSES.contains(response.statusCode())) {
                    throw resolutionFailed();
                }
                String location = response.headers().firstValue("Location").orElseThrow(TransportMapsController::resolutionFailed);
                return TransportMapsUrl.require(link.resolve(location).toString());
            }
        } catch (IOException | IllegalArgumentException | ResponseStatusException exception) {
            throw resolutionFailed();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw resolutionFailed();
        }
    }

    private static ResponseStatusException resolutionFailed() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Impossible d’ouvrir ce lien raccourci Google Maps.");
    }

    record MapLink(@NotBlank @Size(max = TransportMapsUrl.MAX_LENGTH) String url) {}
}
