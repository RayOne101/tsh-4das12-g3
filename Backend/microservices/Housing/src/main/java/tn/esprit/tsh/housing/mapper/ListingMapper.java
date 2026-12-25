package tn.esprit.tsh.housing.mapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tn.esprit.tsh.housing.dto.ListingRequest;
import tn.esprit.tsh.housing.dto.ListingResponse;
import tn.esprit.tsh.housing.dto.PhotoResponse;
import tn.esprit.tsh.housing.entity.HousingListing;
import tn.esprit.tsh.housing.entity.HousingPhoto;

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
        entity.setFurnished(request.furnished());
        entity.setBedroomCount(request.bedroomCount());
        entity.setAvailableFrom(request.availableFrom());
        entity.setType(request.type());
    }

    private String photoUrl(String objectKey) {
        String cleanKey = objectKey == null ? "" : objectKey.replaceAll("^/+", "");
        return publicUrl + "/" + bucket + "/" + cleanKey;
    }
}
