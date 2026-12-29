package tn.esprit.tsh.transport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.InputStream;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class TransportMapsControllerTests {

    private final HttpClient client = mock(HttpClient.class);
    private final TransportMapsController maps = new TransportMapsController(client);

    @Test
    void aFullMapsLinkDoesNotRequireAnHttpRequest() {
        String url = "https://www.google.com/maps/search/?api=1&query=36.8065,10.1815";
        assertEquals(url, maps.resolve(new TransportMapsController.MapLink(url)).url());
        verifyNoInteractions(client);
    }

    @Test
    void resolvesOnlyTheShortLinksAndReturnsTheFullMapsLink() throws Exception {
        String first = "https://maps.app.goo.gl/FirstMap";
        String second = "https://goo.gl/maps/SecondMap";
        String destination = "https://www.google.com/maps/place/Tunis/@36.8065,10.1815,16z";
        var firstResponse = redirect(second);
        var secondResponse = redirect(destination);
        when(client.<InputStream>send(any(HttpRequest.class), any())).thenReturn(firstResponse).thenReturn(secondResponse);

        assertEquals(destination, maps.resolve(new TransportMapsController.MapLink(first)).url());
        var requests = ArgumentCaptor.forClass(HttpRequest.class);
        verify(client, times(2)).send(requests.capture(), any());
        assertEquals(List.of(first, second), requests.getAllValues().stream().map(request -> request.uri().toString()).toList());
    }

    @Test
    void redirectsOutsideMapsOrWithoutALocationAreNotFollowed() throws Exception {
        String input = "https://maps.app.goo.gl/MapLink";
        var unrelatedResponse = redirect("https://example.com/maps/Tunis");
        var missingLocation = redirect(null);
        when(client.<InputStream>send(any(HttpRequest.class), any())).thenReturn(unrelatedResponse).thenReturn(missingLocation);

        for (int attempt = 0; attempt < 2; attempt++) {
            assertEquals(HttpStatus.BAD_GATEWAY, assertThrows(ResponseStatusException.class,
                    () -> maps.resolve(new TransportMapsController.MapLink(input))).getStatusCode());
        }
        verify(client, times(2)).send(any(HttpRequest.class), any());
    }

    @Test
    void aShortLinkRedirectLoopIsBounded() throws Exception {
        String input = "https://maps.app.goo.gl/MapLink";
        var loopResponse = redirect("/MapLink");
        when(client.<InputStream>send(any(HttpRequest.class), any())).thenReturn(loopResponse);

        assertEquals(HttpStatus.BAD_GATEWAY, assertThrows(ResponseStatusException.class,
                () -> maps.resolve(new TransportMapsController.MapLink(input))).getStatusCode());
        verify(client, times(4)).send(any(HttpRequest.class), any());
    }

    @SuppressWarnings("unchecked")
    private static HttpResponse<InputStream> redirect(String url) {
        HttpResponse<InputStream> response = mock(HttpResponse.class);
        Map<String, List<String>> headers = url == null ? Map.of() : Map.of("Location", List.of(url));
        when(response.statusCode()).thenReturn(302);
        when(response.headers()).thenReturn(HttpHeaders.of(headers, (key, value) -> true));
        when(response.body()).thenReturn(InputStream.nullInputStream());
        return response;
    }
}
