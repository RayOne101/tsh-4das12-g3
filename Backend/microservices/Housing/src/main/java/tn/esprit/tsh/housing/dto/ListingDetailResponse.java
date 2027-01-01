package tn.esprit.tsh.housing.dto;
import tn.esprit.tsh.housing.entity.ListingStatus;
import tn.esprit.tsh.housing.entity.ListingType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Détail complet d'une annonce pour la fiche publique. La note de modération
 * est volontairement absente : elle n'est jamais exposée par cet endpoint.
 */
public record ListingDetailResponse(
        UUID id,
        String title,
        String description,
        String address,
        String city,
        String district,
        BigDecimal rent,
        BigDecimal deposit,
        boolean furnished,
        int bedroomCount,
        LocalDate availableFrom,
        ListingType type,
        UUID ownerId,
        ListingStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<PhotoResponse> photos
) {}
