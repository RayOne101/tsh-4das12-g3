package tn.esprit.tsh.housing.mapper;
import tn.esprit.tsh.housing.dto.*;
import tn.esprit.tsh.housing.entity.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
@Component
public class ListingMapper {
 private final String publicUrl; private final String bucket;
 public ListingMapper(@Value("${minio.public-url}") String publicUrl,@Value("${minio.bucket}") String bucket){this.publicUrl=publicUrl;this.bucket=bucket;}
 public ListingResponse toResponse(HousingListing e){return new ListingResponse(e.getId(),e.getTitle(),e.getDescription(),e.getAddress(),e.getCity(),e.getDistrict(),e.getRent(),e.isFurnished(),e.getBedroomCount(),e.getAvailableFrom(),e.getType(),e.getOwnerId(),e.getStatus(),e.getModerationNote(),e.getCreatedAt(),e.getUpdatedAt(),e.getPhotos().stream().map(p->new PhotoResponse(p.getId(),publicUrl+"/"+bucket+"/"+p.getObjectKey(),p.getContentType(),p.getFileSize(),p.getCreatedAt())).toList());}
 public PhotoResponse toPhotoResponse(HousingPhoto p){return new PhotoResponse(p.getId(),publicUrl+"/"+bucket+"/"+p.getObjectKey(),p.getContentType(),p.getFileSize(),p.getCreatedAt());}
 public void apply(HousingListing e,ListingRequest r){e.setTitle(r.title().trim());e.setDescription(r.description());e.setAddress(r.address().trim());e.setCity(r.city().trim());e.setDistrict(r.district()==null?null:r.district().trim());e.setRent(r.rent());e.setFurnished(r.furnished());e.setBedroomCount(r.bedroomCount());e.setAvailableFrom(r.availableFrom());e.setType(r.type());}
}
