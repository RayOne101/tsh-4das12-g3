package tn.esprit.tsh.housing.mapper;

import org.junit.jupiter.api.Test;
import tn.esprit.tsh.housing.dto.ListingContractResponse;
import tn.esprit.tsh.housing.dto.ListingRequest;
import tn.esprit.tsh.housing.entity.HousingListing;
import tn.esprit.tsh.housing.entity.ListingStatus;
import tn.esprit.tsh.housing.entity.ListingType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ListingMapperTest {

    private final ListingMapper mapper = new ListingMapper("http://localhost:9000", "tsh-housing");

    private HousingListing listing() {
        return HousingListing.builder()
                .id(UUID.randomUUID())
                .ownerId(UUID.randomUUID())
                .title("Appartement S+2")
                .address("12 rue des Jasmins")
                .city("Tunis")
                .district("El Manar")
                .rent(new BigDecimal("850.000"))
                .deposit(new BigDecimal("1700.000"))
                .type(ListingType.APARTMENT)
                .status(ListingStatus.APPROVED)
                .availableFrom(LocalDate.now().minusDays(1))
                .photos(new ArrayList<>())
                .build();
    }

    @Test
    void contractResponseMapsAllFieldsAndBuildsFullAddress() {
        HousingListing entity = listing();

        ListingContractResponse response = mapper.toContractResponse(entity);

        assertEquals(entity.getId(), response.id());
        assertEquals(entity.getOwnerId(), response.proprietaireId());
        assertEquals("Appartement S+2", response.titre());
        assertEquals("12 rue des Jasmins, El Manar, Tunis", response.adresse());
        assertEquals(ListingType.APARTMENT, response.typeLogement());
        assertEquals(new BigDecimal("850.000"), response.loyerMensuel());
        assertEquals(new BigDecimal("1700.000"), response.depotGarantie());
        assertTrue(response.disponibilite());
    }

    @Test
    void contractResponseKeepsNullableDepositAndHandlesBlankOrDuplicateAddressParts() {
        HousingListing entity = listing();
        entity.setDeposit(null);
        entity.setAddress("La Marsa, Tunis");
        entity.setDistrict("La Marsa");
        entity.setCity("Tunis");
        entity.setStatus(ListingStatus.PENDING);

        ListingContractResponse response = mapper.toContractResponse(entity);

        assertNull(response.depotGarantie());
        assertEquals("La Marsa, Tunis", response.adresse());
        assertFalse(response.disponibilite());

        entity.setAddress("El Manar 2");
        entity.setDistrict("El Manar");
        entity.setCity("Tunis");
        entity.setStatus(ListingStatus.APPROVED);
        assertEquals("El Manar 2, Tunis", mapper.toContractResponse(entity).adresse());
    }

    @Test
    void availabilityRequiresApprovalAndReachedDate() {
        HousingListing entity = listing();
        entity.setAvailableFrom(LocalDate.now().plusDays(1));
        assertFalse(mapper.toContractResponse(entity).disponibilite());

        entity.setAvailableFrom(LocalDate.now());
        assertTrue(mapper.toContractResponse(entity).disponibilite());

        entity.setStatus(ListingStatus.REJECTED);
        assertFalse(mapper.toContractResponse(entity).disponibilite());
    }

    @Test
    void applyStoresOptionalDepositFromRequest() {
        HousingListing entity = listing();
        ListingRequest request = new ListingRequest(
                "Studio", "Desc", "Rue 1", "Tunis", null,
                new BigDecimal("600.000"), true, 1, LocalDate.now(), ListingType.STUDIO,
                new BigDecimal("1200.000"));

        mapper.apply(entity, request);

        assertEquals(new BigDecimal("1200.000"), entity.getDeposit());
        assertNull(entity.getDistrict());
    }

    @Test
    void applyKeepsExistingDepositWhenRequestOmitsIt() {
        HousingListing entity = listing();
        entity.setDeposit(new BigDecimal("1700.000"));
        ListingRequest request = new ListingRequest(
                "Titre modifié", "Desc", "Rue 1", "Tunis", null,
                new BigDecimal("600.000"), true, 1, LocalDate.now(), ListingType.STUDIO);

        mapper.apply(entity, request);

        assertEquals(new BigDecimal("1700.000"), entity.getDeposit());
        assertEquals("Titre modifié", entity.getTitle());
    }

    @Test
    void applyClearsDepositWhenExplicitlyNull() {
        HousingListing entity = listing();
        entity.setDeposit(new BigDecimal("1700.000"));
        ListingRequest request = new ListingRequest(
                "Titre modifié", "Desc", "Rue 1", "Tunis", null,
                new BigDecimal("600.000"), true, 1, LocalDate.now(), ListingType.STUDIO,
                null);

        mapper.apply(entity, request);

        assertNull(entity.getDeposit());
    }
}
