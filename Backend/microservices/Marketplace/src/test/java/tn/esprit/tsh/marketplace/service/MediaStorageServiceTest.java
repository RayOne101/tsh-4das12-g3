package tn.esprit.tsh.marketplace.service;

import io.minio.MinioClient;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class MediaStorageServiceTest {

    private final MediaStorageService service = new MediaStorageService(
            mock(MinioClient.class), "tsh-marketplace", "http://localhost:9000");

    @Test
    void validatePhotoAcceptsJpegPngWebpUnder2Mb() {
        MockMultipartFile jpg = new MockMultipartFile("file", "sofa.jpg", "image/jpeg", new byte[]{1, 2, 3});
        MockMultipartFile png = new MockMultipartFile("file", "sofa.png", "image/png", new byte[]{1, 2, 3});
        MockMultipartFile webp = new MockMultipartFile("file", "sofa.webp", "image/webp", new byte[]{1, 2, 3});

        assertThat(service.validatePhoto(jpg)).isEqualTo("jpg");
        assertThat(service.validatePhoto(png)).isEqualTo("png");
        assertThat(service.validatePhoto(webp)).isEqualTo("webp");
    }

    @Test
    void validatePhotoRejectsEmptyUnsupportedOrOversized() {
        MockMultipartFile empty = new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]);
        MockMultipartFile pdf = new MockMultipartFile("file", "doc.pdf", "application/pdf", new byte[]{1, 2});
        MockMultipartFile big = new MockMultipartFile("file", "big.jpg", "image/jpeg", new byte[2 * 1024 * 1024 + 1]);

        assertThatThrownBy(() -> service.validatePhoto(empty)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.validatePhoto(pdf)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.validatePhoto(big)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void validatePhotoAcceptsExtensionFallbackForGenericMimeAndBlankPublicUrl() throws Exception {
        MockMultipartFile octetJpg = new MockMultipartFile(
                "file", "photo.JPEG", "application/octet-stream", new byte[]{1, 2, 3});
        assertThat(service.validatePhoto(octetJpg)).isEqualTo("jpg");

        MinioClient client = mock(MinioClient.class);
        MediaStorageService blankUrlService = new MediaStorageService(client, "tsh-marketplace", "   ");
        String url = blankUrlService.uploadPhoto(java.util.UUID.randomUUID(), octetJpg);
        assertThat(url).startsWith("http://localhost:9000/tsh-marketplace/annonces/");
    }
}
