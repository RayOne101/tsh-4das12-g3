package tn.esprit.tsh.marketplace.service;

import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.SetBucketPolicyArgs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Stocke les photos d'annonces dans MinIO et renvoie leur URL publique.
 */
@Service
public class MediaStorageService {

    private static final Logger log = LoggerFactory.getLogger(MediaStorageService.class);
    private static final long MAX_SIZE_BYTES = 2L * 1024 * 1024;
    private static final Map<String, String> ALLOWED_TYPES = Map.of(
            "image/jpeg", "jpg",
            "image/jpg", "jpg",
            "image/png", "png",
            "image/webp", "webp");

    private static final Map<String, String> EXTENSION_MIME = Map.of(
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "webp", "image/webp");

    private final MinioClient minioClient;
    private final String bucket;
    private final String publicUrl;

    public MediaStorageService(MinioClient minioClient,
                               @Value("${minio.bucket:tsh-marketplace}") String bucket,
                               @Value("${minio.public-url:http://localhost:9000}") String publicUrl) {
        this.minioClient = minioClient;
        this.bucket = bucket;
        String resolvedUrl = (publicUrl == null || publicUrl.isBlank())
                ? "http://localhost:9000"
                : publicUrl.trim();
        this.publicUrl = resolvedUrl.endsWith("/")
                ? resolvedUrl.substring(0, resolvedUrl.length() - 1)
                : resolvedUrl;
    }

    /** Valide la presence, la taille et le type MIME (ou extension) d'une photo avant upload. */
    public String validatePhoto(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fichier image obligatoire");
        }
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image trop lourde (2 Mo maximum)");
        }
        String rawType = file.getContentType();
        String normalizedType = rawType == null
                ? ""
                : rawType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        String extension = ALLOWED_TYPES.get(normalizedType);
        if (extension == null && (normalizedType.isEmpty() || "application/octet-stream".equals(normalizedType))) {
            extension = extensionFromFilename(file.getOriginalFilename());
        }
        if (extension == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Format non supporte (jpeg, png, webp)");
        }
        return extension;
    }

    /** Televerse la photo d'une annonce et renvoie son URL publique. */
    public String uploadPhoto(UUID annonceId, MultipartFile file) {
        String extension = validatePhoto(file);
        String objectKey = "annonces/" + annonceId + "/" + UUID.randomUUID() + "." + extension;
        String contentType = resolveContentType(file.getContentType(), extension);

        try (InputStream content = file.getInputStream()) {
            ensureBucketExists();
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .stream(content, file.getSize(), -1)
                    .contentType(contentType)
                    .build());
        } catch (Exception e) {
            log.error("Echec upload photo MinIO (bucket={}, key={}) : {}", bucket, objectKey, e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Stockage des images indisponible", e);
        }

        return publicUrl + "/" + bucket + "/" + objectKey;
    }

    private String extensionFromFilename(String filename) {
        if (filename == null) {
            return null;
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return null;
        }
        String ext = filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!EXTENSION_MIME.containsKey(ext)) {
            return null;
        }
        return "jpeg".equals(ext) ? "jpg" : ext;
    }

    private String resolveContentType(String rawContentType, String extension) {
        if (rawContentType != null && ALLOWED_TYPES.containsKey(rawContentType.split(";")[0].trim().toLowerCase(Locale.ROOT))) {
            String normalized = rawContentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
            return "image/jpg".equals(normalized) ? "image/jpeg" : normalized;
        }
        return EXTENSION_MIME.getOrDefault(extension, "image/jpeg");
    }

    private void ensureBucketExists() throws Exception {
        if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            log.info("Bucket MinIO '{}' cree automatiquement", bucket);
            try {
                String policy = """
                        {
                          "Version": "2012-10-17",
                          "Statement": [
                            {
                              "Effect": "Allow",
                              "Principal": {"AWS": ["*"]},
                              "Action": ["s3:GetObject"],
                              "Resource": ["arn:aws:s3:::%s/*"]
                            }
                          ]
                        }
                        """.formatted(bucket);
                minioClient.setBucketPolicy(SetBucketPolicyArgs.builder()
                        .bucket(bucket)
                        .config(policy)
                        .build());
            } catch (Exception policyErr) {
                log.debug("Impossible d'appliquer la politique publique sur '{}' : {}", bucket, policyErr.getMessage());
            }
        }
    }
}
