package tn.esprit.tsh.housing.entity;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.UUID;
@Entity @Table(name="housing_favorites",uniqueConstraints=@UniqueConstraint(name="uk_favorite_user_listing",columnNames={"user_id","listing_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HousingFavorite {
 @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
 @Column(name="user_id",nullable=false) private UUID userId;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="listing_id",nullable=false) private HousingListing listing;
 @Column(name="created_at",nullable=false,updatable=false) private LocalDateTime createdAt;
 @PrePersist void onCreate(){createdAt=LocalDateTime.now();}
}
