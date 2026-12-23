package tn.esprit.tsh.housing.dto;
import jakarta.validation.constraints.*;
import tn.esprit.tsh.housing.entity.ListingType;
import java.math.BigDecimal;
import java.time.LocalDate;
public record ListingRequest(@NotBlank @Size(max=160) String title,@Size(max=4000) String description,@NotBlank @Size(max=300) String address,@NotBlank @Size(max=100) String city,@Size(max=120) String district,@NotNull @DecimalMin("0.0") @Digits(integer=9,fraction=3) BigDecimal rent,boolean furnished,@Min(0) @Max(30) int bedroomCount,@NotNull LocalDate availableFrom,@NotNull ListingType type) {}
