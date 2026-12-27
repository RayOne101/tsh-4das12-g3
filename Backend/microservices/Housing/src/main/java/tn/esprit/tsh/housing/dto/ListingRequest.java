package tn.esprit.tsh.housing.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tn.esprit.tsh.housing.entity.ListingType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Requête de création/modification d'une annonce.
 *
 * Le champ optionnel {@code deposit} distingue trois cas :
 * - absent du JSON : la valeur existante est conservée lors d'un PUT ;
 * - explicitement {@code null} : le dépôt est effacé ;
 * - valeur numérique : le dépôt est créé ou mis à jour.
 */
public class ListingRequest {

    @NotBlank
    @Size(max = 160)
    private String title;

    @Size(max = 4000)
    private String description;

    @NotBlank
    @Size(max = 300)
    private String address;

    @NotBlank
    @Size(max = 100)
    private String city;

    @Size(max = 120)
    private String district;

    @NotNull
    @DecimalMin("0.0")
    @Digits(integer = 9, fraction = 3)
    private BigDecimal rent;

    private boolean furnished;

    @Min(0)
    @Max(30)
    private int bedroomCount;

    @NotNull
    private LocalDate availableFrom;

    @NotNull
    private ListingType type;

    @DecimalMin("0.0")
    @Digits(integer = 9, fraction = 3)
    private BigDecimal deposit;

    private boolean depositProvided;

    public ListingRequest() {
    }

    /** Constructeur de compatibilité pour les appelants existants sans dépôt de garantie. */
    public ListingRequest(
            String title,
            String description,
            String address,
            String city,
            String district,
            BigDecimal rent,
            boolean furnished,
            int bedroomCount,
            LocalDate availableFrom,
            ListingType type
    ) {
        this(title, description, address, city, district, rent, furnished,
                bedroomCount, availableFrom, type, null, false);
    }

    public ListingRequest(
            String title,
            String description,
            String address,
            String city,
            String district,
            BigDecimal rent,
            boolean furnished,
            int bedroomCount,
            LocalDate availableFrom,
            ListingType type,
            BigDecimal deposit
    ) {
        this(title, description, address, city, district, rent, furnished,
                bedroomCount, availableFrom, type, deposit, true);
    }

    private ListingRequest(
            String title,
            String description,
            String address,
            String city,
            String district,
            BigDecimal rent,
            boolean furnished,
            int bedroomCount,
            LocalDate availableFrom,
            ListingType type,
            BigDecimal deposit,
            boolean depositProvided
    ) {
        this.title = title;
        this.description = description;
        this.address = address;
        this.city = city;
        this.district = district;
        this.rent = rent;
        this.furnished = furnished;
        this.bedroomCount = bedroomCount;
        this.availableFrom = availableFrom;
        this.type = type;
        this.deposit = deposit;
        this.depositProvided = depositProvided;
    }

    public String title() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String description() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String address() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String city() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public String district() {
        return district;
    }

    public void setDistrict(String district) {
        this.district = district;
    }

    public BigDecimal rent() {
        return rent;
    }

    public void setRent(BigDecimal rent) {
        this.rent = rent;
    }

    public boolean furnished() {
        return furnished;
    }

    public void setFurnished(boolean furnished) {
        this.furnished = furnished;
    }

    public int bedroomCount() {
        return bedroomCount;
    }

    public void setBedroomCount(int bedroomCount) {
        this.bedroomCount = bedroomCount;
    }

    public LocalDate availableFrom() {
        return availableFrom;
    }

    public void setAvailableFrom(LocalDate availableFrom) {
        this.availableFrom = availableFrom;
    }

    public ListingType type() {
        return type;
    }

    public void setType(ListingType type) {
        this.type = type;
    }

    public BigDecimal deposit() {
        return deposit;
    }

    @JsonAlias("depotGarantie")
    public void setDeposit(BigDecimal deposit) {
        this.deposit = deposit;
        this.depositProvided = true;
    }

    /** Vrai si le champ deposit était présent dans le JSON (valeur ou null explicite). */
    public boolean depositProvided() {
        return depositProvided;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ListingRequest other)) {
            return false;
        }
        return furnished == other.furnished
                && bedroomCount == other.bedroomCount
                && depositProvided == other.depositProvided
                && Objects.equals(title, other.title)
                && Objects.equals(description, other.description)
                && Objects.equals(address, other.address)
                && Objects.equals(city, other.city)
                && Objects.equals(district, other.district)
                && Objects.equals(rent, other.rent)
                && Objects.equals(availableFrom, other.availableFrom)
                && Objects.equals(type, other.type)
                && Objects.equals(deposit, other.deposit);
    }

    @Override
    public int hashCode() {
        return Objects.hash(title, description, address, city, district, rent, furnished,
                bedroomCount, availableFrom, type, deposit, depositProvided);
    }
}
