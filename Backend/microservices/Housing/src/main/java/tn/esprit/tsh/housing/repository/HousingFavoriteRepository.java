package tn.esprit.tsh.housing.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.tsh.housing.entity.HousingFavorite;
import tn.esprit.tsh.housing.entity.ListingStatus;

import java.util.List;
import java.util.UUID;

public interface HousingFavoriteRepository extends JpaRepository<HousingFavorite, UUID> {

    boolean existsByUserIdAndListingId(UUID userId, UUID listingId);

    void deleteByUserIdAndListingId(UUID userId, UUID listingId);

    /**
     * Charge le favori et son annonce en une seule requête, filtrés sur le statut courant
     * de l'annonce (seules les annonces publiées restent visibles dans les favoris).
     */
    @Query("select f from HousingFavorite f join fetch f.listing l "
            + "where f.userId = :userId and l.status = :status order by f.createdAt desc")
    List<HousingFavorite> findByUserIdAndListingStatus(
            @Param("userId") UUID userId,
            @Param("status") ListingStatus status
    );
}
