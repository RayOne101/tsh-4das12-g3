package tn.esprit.tsh.contract.service;

import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

/**
 * Stocke et recupere les documents PDF (contrats et recus) dans le bucket MinIO tsh-contracts.
 */
@Service
public class DocumentStorageService {

    private final MinioClient minioClient;
    private final String bucket;
    private final String publicUrl;

    public DocumentStorageService(MinioClient minioClient,
                                  @Value("${minio.bucket:tsh-contracts}") String bucket,
                                  @Value("${minio.public-url:http://localhost:9000}") String publicUrl) {
        this.minioClient = minioClient;
        this.bucket = bucket;
        this.publicUrl = publicUrl;
    }

    public String uploadPdf(String objectKey, byte[] pdfBytes) {
        if (pdfBytes == null || pdfBytes.length == 0) {
            throw new IllegalArgumentException("Le contenu PDF est vide");
        }
        try (InputStream content = new ByteArrayInputStream(pdfBytes)) {
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .stream(content, pdfBytes.length, -1)
                    .contentType("application/pdf")
                    .build());
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Stockage documentaire MinIO indisponible", e);
        }
        return publicUrl + "/" + bucket + "/" + objectKey;
    }

    public byte[] downloadPdf(String urlOrKey) {
        String objectKey = extractObjectKey(urlOrKey);
        try (InputStream stream = minioClient.getObject(GetObjectArgs.builder()
                .bucket(bucket)
                .object(objectKey)
                .build())) {
            return stream.readAllBytes();
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Impossible de recuperer le document PDF", e);
        }
    }

    private String extractObjectKey(String urlOrKey) {
        if (urlOrKey == null || urlOrKey.isBlank()) {
            throw new IllegalArgumentException("Chemin du document PDF manquant");
        }
        String marker = "/" + bucket + "/";
        int idx = urlOrKey.indexOf(marker);
        if (idx >= 0) {
            return urlOrKey.substring(idx + marker.length());
        }
        return urlOrKey;
    }
}
