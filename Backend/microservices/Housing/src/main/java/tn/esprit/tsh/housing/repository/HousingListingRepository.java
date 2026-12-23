package tn.esprit.tsh.housing.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import tn.esprit.tsh.housing.entity.HousingListing;
import tn.esprit.tsh.housing.entity.ListingStatus;
import java.util.UUID;
public interface HousingListingRepository extends JpaRepository<HousingListing,UUID>, JpaSpecificationExecutor<HousingListing> {
 org.springframework.data.domain.Page<HousingListing> findByStatus(ListingStatus status,org.springframework.data.domain.Pageable pageable);
 org.springframework.data.domain.Page<HousingListing> findByOwnerId(UUID ownerId,org.springframework.data.domain.Pageable pageable);
 boolean existsByIdAndStatus(UUID id,ListingStatus status);
}
