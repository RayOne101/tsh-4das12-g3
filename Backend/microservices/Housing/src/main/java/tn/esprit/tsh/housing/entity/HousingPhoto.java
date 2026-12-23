package tn.esprit.tsh.housing.entity;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.UUID;
@Entity @Table(name="housing_photos",indexes=@Index(name="idx_housing_photo_listing",columnList="listing_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HousingPhoto {
 @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="listing_id",nullable=false) private HousingListing listing;
 @Column(name="object_key",nullable=false,unique=true,length=500) private String objectKey;
 @Column(name="content_type",nullable=false,length=100) private String contentType;
 @Column(name="file_size",nullable=false) private long fileSize;
 @Column(name="created_at",nullable=false,updatable=false) private LocalDateTime createdAt;
 @PrePersist void onCreate(){createdAt=LocalDateTime.now();}
}
