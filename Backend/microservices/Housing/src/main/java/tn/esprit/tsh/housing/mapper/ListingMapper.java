package tn.esprit.tsh.housing.mapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tn.esprit.tsh.housing.dto.ListingContractResponse;
import tn.esprit.tsh.housing.dto.ListingDetailResponse;
import tn.esprit.tsh.housing.dto.ListingRequest;
import tn.esprit.tsh.housing.dto.ListingResponse;
import tn.esprit.tsh.housing.dto.PhotoResponse;
import tn.esprit.tsh.housing.entity.HousingListing;
import tn.esprit.tsh.housing.entity.HousingPhoto;
import tn.esprit.tsh.housing.entity.ListingStatus;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class ListingMapper {

    private final String publicUrl;
    private final String bucket;

    public ListingMapper(
            @Value("${minio.public-url}") String publicUrl,
            @Value("${minio.bucket}") String bucket
    ) {
        this.publicUrl = publicUrl == null ? "" : publicUrl.replaceAll("/+$", "");
        this.bucket = bucket == null ? "" : bucket.replaceAll("^/+|/+$", "");
    }

    public ListingResponse toResponse(HousingListing entity) {
        return new ListingResponse(
                entity.getId(),
                entity.getTitle(),
                entity.getDescription(),
                entity.getAddress(),
                entity.getCity(),
                entity.getDistrict(),
                entity.getRent(),
                entity.isFurnished(),
                entity.getBedroomCount(),
                entity.getAvailableFrom(),
                entity.getType(),
                entity.getOwnerId(),
                entity.getStatus(),
                entity.getModerationNote(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getPhotos().stream().map(this::toPhotoResponse).toList()
        );
    }

    /**
     * Détail complet de la fiche publique : tous les champs persistés et les photos,
     * sans la note de modération.
     */
    public ListingDetailResponse toDetailResponse(HousingListing entity) {
        return new ListingDetailResponse(
                entity.getId(),
                entity.getTitle(),
                entity.getDescription(),
                entity.getAddress(),
                entity.getCity(),
                entity.getDistrict(),
                entity.getRent(),
                entity.getDeposit(),
                entity.isFurnished(),
                entity.getBedroomCount(),
                entity.getAvailableFrom(),
                entity.getType(),
                entity.getOwnerId(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getPhotos().stream().map(this::toPhotoResponse).toList()
        );
    }

    /**
     * Projection contractuelle d'un logement : identifiant, propriétaire Keycloak
     * (UUID du sujet JWT), adresse complète reconstruite, type réel, loyer,
     * dépôt de garantie éventuel et disponibilité effective.
     */
    public ListingContractResponse toContractResponse(HousingListing entity) {
        return new ListingContractResponse(
                entity.getId(),
                entity.getOwnerId(),
                entity.getTitle(),
                fullAddress(entity),
                entity.getType(),
                entity.getRent(),
                entity.getDeposit(),
                isAvailable(entity)
        );
    }

    public PhotoResponse toPhotoResponse(HousingPhoto photo) {
        return new PhotoResponse(
                photo.getId(),
                photoUrl(photo.getObjectKey()),
                photo.getContentType(),
                photo.getFileSize(),
                photo.getCreatedAt()
        );
    }

    public void apply(HousingListing entity, ListingRequest request) {
        entity.setTitle(request.title().trim());
        entity.setDescription(request.description());
        entity.setAddress(request.address().trim());
        entity.setCity(request.city().trim());
        entity.setDistrict(request.district() == null || request.district().isBlank() ? null : request.district().trim());
        entity.setRent(request.rent());
        if (request.depositProvided()) {
            // Champ absent : on conserve le dépôt existant ; null explicite : suppression.
            entity.setDeposit(request.deposit());
        }
        entity.setFurnished(request.furnished());
        entity.setBedroomCount(request.bedroomCount());
        entity.setAvailableFrom(request.availableFrom());
        entity.setType(request.type());
    }

    /**
     * Adresse complète construite à partir des seuls champs persistés
     * (address, district, city), sans doublonner un segment déjà présent.
     */
    private String fullAddress(HousingListing entity) {
        List<String> parts = new ArrayList<>();
        for (String raw : new String[]{entity.getAddress(), entity.getDistrict(), entity.getCity()}) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String candidate = raw.trim();
            String normalized = candidate.toLowerCase(Locale.ROOT);
            boolean alreadyCovered = parts.stream()
                    .map(part -> part.toLowerCase(Locale.ROOT))
                    .anyMatch(part -> part.equals(normalized) || part.contains(normalized));
            if (!alreadyCovered) {
                parts.add(candidate);
            }
        }
        return String.join(", ", parts);
    }

    /**
     * Disponibilité réelle : annonce publiée (APPROVED) et date de disponibilité atteinte.
     * Une annonce non publiée ou dont la date est future n'est pas disponible à la location.
     */
    private boolean isAvailable(HousingListing entity) {
        if (entity.getStatus() != ListingStatus.APPROVED) {
            return false;
        }
        LocalDate availableFrom = entity.getAvailableFrom();
        return availableFrom == null || !availableFrom.isAfter(LocalDate.now());
    }

    private String photoUrl(String objectKey) {
        String cleanKey = objectKey == null ? "" : objectKey.replaceAll("^/+", "");
        return publicUrl + "/" + bucket + "/" + cleanKey;
    }
}
