package tn.esprit.tsh.transport.controller;

import java.util.Base64;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

record TransportMoveAttachments(String googleMapsUrl, String furniturePhotosData) {

    static final int MAX_PHOTOS = 4;
    static final int MAX_PHOTO_LENGTH = 300_000;

    static TransportMoveAttachments from(String url, List<String> photos) {
        return new TransportMoveAttachments(null, "").withChanges(url, photos);
    }

    TransportMoveAttachments withChanges(String url, List<String> photos) {
        return new TransportMoveAttachments(
                url == null ? googleMapsUrl : normalizeMapsUrl(url),
                photos == null ? furniturePhotosData : encodePhotos(photos));
    }

    static List<String> decodePhotos(String data) {
        // Validated Base64 data URLs contain no newlines.
        return data.isEmpty() ? List.of() : data.lines().toList();
    }

    private static String normalizeMapsUrl(String value) {
        return TransportText.isBlank(value) ? null : TransportMapsUrl.require(value).toString();
    }

    private static String encodePhotos(List<String> photos) {
        for (String photo : photos) {
            int separator = photo.indexOf(',');
            if (separator < 0) {
                throw invalidPhoto();
            }
            byte[] bytes;
            try {
                bytes = Base64.getDecoder().decode(photo.substring(separator + 1));
            } catch (IllegalArgumentException exception) {
                throw invalidPhoto();
            }
            boolean valid = switch (photo.substring(0, separator)) {
                case "data:image/jpeg;base64" -> startsWith(bytes, 0, 0xff, 0xd8, 0xff);
                case "data:image/png;base64" -> startsWith(bytes, 0, 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a);
                case "data:image/webp;base64" -> startsWith(bytes, 0, 'R', 'I', 'F', 'F')
                        && startsWith(bytes, 8, 'W', 'E', 'B', 'P');
                default -> false;
            };
            if (!valid) {
                throw invalidPhoto();
            }
        }
        return String.join("\n", photos);
    }

    private static boolean startsWith(byte[] bytes, int offset, int... header) {
        if (bytes.length < offset + header.length) {
            return false;
        }
        for (int index = 0; index < header.length; index++) {
            if (Byte.toUnsignedInt(bytes[offset + index]) != header[index]) {
                return false;
            }
        }
        return true;
    }

    private static ResponseStatusException invalidPhoto() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ajoute des photos au format JPEG, PNG ou WebP.");
    }
}
