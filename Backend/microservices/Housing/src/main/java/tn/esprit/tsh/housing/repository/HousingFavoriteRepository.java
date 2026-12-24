package tn.esprit.tsh.housing.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.tsh.housing.entity.HousingFavorite;
import java.util.List;
import java.util.UUID;
public interface HousingFavoriteRepository extends JpaRepository<HousingFavorite,UUID> {
 boolean existsByUserIdAndListingId(UUID userId,UUID listingId);
 void deleteByUserIdAndListingId(UUID userId,UUID listingId);
 List<HousingFavorite> findByUserIdOrderByCreatedAtDesc(UUID userId);
}
