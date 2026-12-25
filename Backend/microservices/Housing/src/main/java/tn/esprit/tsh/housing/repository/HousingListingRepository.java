package tn.esprit.tsh.housing.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import tn.esprit.tsh.housing.entity.HousingListing;
import tn.esprit.tsh.housing.entity.ListingStatus;

import java.util.UUID;

public interface HousingListingRepository extends JpaRepository<HousingListing, UUID>, JpaSpecificationExecutor<HousingListing> {

    Page<HousingListing> findByStatus(ListingStatus status, Pageable pageable);

    Page<HousingListing> findByOwnerIdAndStatusNot(UUID ownerId, ListingStatus status, Pageable pageable);

    boolean existsByIdAndStatus(UUID id, ListingStatus status);
}
