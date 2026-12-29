package tn.esprit.tsh.housing.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.tsh.housing.entity.HousingPhoto;

import java.util.Optional;
import java.util.UUID;

public interface HousingPhotoRepository extends JpaRepository<HousingPhoto, UUID> {

    Optional<HousingPhoto> findByIdAndListingId(UUID id, UUID listingId);

    long countByListingId(UUID listingId);
}
