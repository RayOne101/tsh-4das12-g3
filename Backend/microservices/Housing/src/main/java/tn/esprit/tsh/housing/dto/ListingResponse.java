package tn.esprit.tsh.housing.dto;
import tn.esprit.tsh.housing.entity.ListingStatus;
import tn.esprit.tsh.housing.entity.ListingType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
public record ListingResponse(UUID id,String title,String description,String address,String city,String district,BigDecimal rent,boolean furnished,int bedroomCount,LocalDate availableFrom,ListingType type,UUID ownerId,ListingStatus status,String moderationNote,LocalDateTime createdAt,LocalDateTime updatedAt,List<PhotoResponse> photos) {}
