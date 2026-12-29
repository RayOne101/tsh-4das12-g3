package tn.esprit.tsh.transport.controller;

import java.net.URI;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class TransportMapsUrl {

    static final int MAX_LENGTH = 2048;
    private static final Set<String> GOOGLE_HOSTS = Set.of(
            "google.com", "www.google.com", "google.fr", "www.google.fr", "google.tn", "www.google.tn");

    private TransportMapsUrl() {}

    static URI require(String value) {
        if (value == null || value.length() > MAX_LENGTH) {
            throw invalidUrl();
        }
        URI uri;
        try {
            uri = URI.create(TransportText.stripWhitespace(value)).normalize();
        } catch (IllegalArgumentException exception) {
            throw invalidUrl();
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)) {
            throw invalidUrl();
        }

        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getPath();
        String pathWithTrailingSlash = path + "/";
        if (path.indexOf('\\') >= 0 || pathWithTrailingSlash.contains("/../") || pathWithTrailingSlash.contains("/./")) {
            throw invalidUrl();
        }
        boolean mapsPath = "/maps".equals(path) || path.startsWith("/maps/");
        boolean allowed = switch (host) {
            case "maps.google.com" -> path.isEmpty() || "/".equals(path) || mapsPath;
            case "maps.app.goo.gl" -> uri.getRawPath().matches("/[A-Za-z0-9_-]+/?");
            case "goo.gl" -> uri.getRawPath().matches("/maps/[A-Za-z0-9_-]+/?");
            default -> GOOGLE_HOSTS.contains(host) && mapsPath;
        };
        if (!allowed) {
            throw invalidUrl();
        }
        return uri;
    }

    static boolean isShortLink(URI uri) {
        return "maps.app.goo.gl".equalsIgnoreCase(uri.getHost()) || "goo.gl".equalsIgnoreCase(uri.getHost());
    }

    private static ResponseStatusException invalidUrl() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ajoute un lien de partage Google Maps valide.");
    }
}
