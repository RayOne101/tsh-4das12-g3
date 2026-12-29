package tn.esprit.tsh.housing.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.housing.dto.ListingContractResponse;
import tn.esprit.tsh.housing.dto.ListingRequest;
import tn.esprit.tsh.housing.dto.ListingResponse;
import tn.esprit.tsh.housing.dto.PhotoResponse;
import tn.esprit.tsh.housing.entity.HousingFavorite;
import tn.esprit.tsh.housing.entity.HousingListing;
import tn.esprit.tsh.housing.entity.HousingPhoto;
import tn.esprit.tsh.housing.entity.ListingStatus;
import tn.esprit.tsh.housing.entity.ListingType;
import tn.esprit.tsh.housing.exception.ConflictException;
import tn.esprit.tsh.housing.exception.ForbiddenException;
import tn.esprit.tsh.housing.exception.ResourceNotFoundException;
import tn.esprit.tsh.housing.exception.StorageException;
import tn.esprit.tsh.housing.mapper.ListingMapper;
import tn.esprit.tsh.housing.repository.HousingFavoriteRepository;
import tn.esprit.tsh.housing.repository.HousingListingRepository;
import tn.esprit.tsh.housing.repository.HousingPhotoRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HousingServiceTest {

    @Mock HousingListingRepository listings;
    @Mock HousingPhotoRepository photos;
    @Mock HousingFavoriteRepository favorites;
    @Mock ListingMapper mapper;
    @Mock MediaStorageService storage;

    HousingService service;
    UUID owner;
    UUID id;
    HousingListing listing;

    @BeforeEach
    void setup() {
        service = new HousingService(listings, photos, favorites, mapper, storage);
        owner = UUID.randomUUID();
        id = UUID.randomUUID();
        listing = HousingListing.builder()
                .id(id).ownerId(owner).status(ListingStatus.APPROVED)
                .moderationNote("ancienne note")
                .photos(new ArrayList<>())
                .build();
    }

    private ListingRequest request() {
        return new ListingRequest("Studio", "Desc", "Rue 1", "Tunis", "Centre",
                new BigDecimal("600"), true, 1, LocalDate.now(), ListingType.STUDIO);
    }

    private MockMultipartFile png(String name) {
        return new MockMultipartFile("file", name, "image/png", new byte[]{1, 2, 3});
    }

    // ---------- Création / lecture / mise à jour ----------

    @Test
    void createSetsOwnerAndPending() {
        when(listings.save(any())).thenAnswer(i -> i.getArgument(0));
        service.create(owner, request());
        verify(mapper).apply(any(), eq(request()));
        verify(listings).save(org.mockito.ArgumentMatchers.argThat(
                x -> x.getOwnerId().equals(owner) && x.getStatus() == ListingStatus.PENDING));
    }

    @Test
    void updateOwnerResetsModeration() {
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        when(listings.save(any())).thenAnswer(i -> i.getArgument(0));
        service.update(id, owner, request(), false);
        assertEquals(ListingStatus.PENDING, listing.getStatus());
        assertNull(listing.getModerationNote());
    }

    @Test
    void updateRejectsAnotherOwner() {
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        assertThrows(ForbiddenException.class, () -> service.update(id, UUID.randomUUID(), request(), false));
        verify(listings, never()).save(any());
    }

    @Test
    void adminCanUpdate() {
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        when(listings.save(any())).thenAnswer(i -> i.getArgument(0));
        assertDoesNotThrow(() -> service.update(id, UUID.randomUUID(), request(), true));
        assertEquals(ListingStatus.PENDING, listing.getStatus());
    }

    @Test
    void updateRefusesRemovedListing() {
        listing.setStatus(ListingStatus.REMOVED);
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        assertThrows(ResourceNotFoundException.class, () -> service.update(id, owner, request(), false));
        verify(mapper, never()).apply(any(), any());
    }

    // ---------- Suppression logique ----------

    @Test
    void removeIsLogicalAndOwnerOnly() {
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        service.remove(id, owner, false);
        assertEquals(ListingStatus.REMOVED, listing.getStatus());
        verify(listings).save(listing);
    }

    @Test
    void removeRejectsAnotherUser() {
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        assertThrows(ForbiddenException.class, () -> service.remove(id, UUID.randomUUID(), false));
        assertEquals(ListingStatus.APPROVED, listing.getStatus());
    }

    @Test
    void adminCanRemoveAnyListing() {
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        service.remove(id, UUID.randomUUID(), true);
        assertEquals(ListingStatus.REMOVED, listing.getStatus());
    }

    @Test
    void removeAlreadyRemovedConflicts() {
        listing.setStatus(ListingStatus.REMOVED);
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        assertThrows(ConflictException.class, () -> service.remove(id, owner, false));
    }

    // ---------- Visibilité ----------

    @Test
    void publicGetHidesPendingFromOtherUsers() {
        listing.setStatus(ListingStatus.PENDING);
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        assertThrows(ResourceNotFoundException.class, () -> service.get(id, UUID.randomUUID(), false));
    }

    @Test
    void publicGetHidesNonApprovedFromAnonymous() {
        listing.setStatus(ListingStatus.REJECTED);
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        assertThrows(ResourceNotFoundException.class, () -> service.get(id, null, false));
    }

    @Test
    void ownerSeesOwnPendingAndRejectedListings() {
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        for (ListingStatus status : List.of(ListingStatus.PENDING, ListingStatus.REJECTED, ListingStatus.APPROVED)) {
            listing.setStatus(status);
            assertDoesNotThrow(() -> service.get(id, owner, false));
        }
    }

    @Test
    void removedListingIsHiddenFromOwnerButVisibleToAdmin() {
        listing.setStatus(ListingStatus.REMOVED);
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        assertThrows(ResourceNotFoundException.class, () -> service.get(id, owner, false));
        assertDoesNotThrow(() -> service.get(id, null, true));
    }

    @Test
    void getContractInfoUsesSameVisibilityRulesAndContractMapper() {
        var mapped = new ListingContractResponse(id, owner, "Titre", "Adresse",
                ListingType.STUDIO, new BigDecimal("600.000"), null, true);
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        when(mapper.toContractResponse(listing)).thenReturn(mapped);

        assertEquals(mapped, service.getContractInfo(id, null, false));
        verify(mapper).toContractResponse(listing);

        listing.setStatus(ListingStatus.PENDING);
        assertThrows(ResourceNotFoundException.class, () -> service.getContractInfo(id, null, false));
        assertDoesNotThrow(() -> service.getContractInfo(id, owner, false));
        assertDoesNotThrow(() -> service.getContractInfo(id, null, true));
    }

    @Test
    void mineExcludesRemovedListings() {
        var page = PageRequest.of(0, 10);
        Page<HousingListing> result = new PageImpl<>(List.of(listing));
        when(listings.findByOwnerIdAndStatusNot(owner, ListingStatus.REMOVED, page)).thenReturn(result);
        var responses = service.mine(owner, page);
        assertEquals(1, responses.getTotalElements());
        verify(listings).findByOwnerIdAndStatusNot(owner, ListingStatus.REMOVED, page);
    }

    // ---------- Recherche ----------

    @Test
    void searchCombinesCriteriaAndReturnsPage() {
        var page = PageRequest.of(0, 10);
        when(listings.findAll(any(org.springframework.data.jpa.domain.Specification.class), eq(page)))
                .thenReturn(new PageImpl<>(List.of(listing)));
        var result = service.search("Tunis", "Centre", ListingType.STUDIO, BigDecimal.ZERO,
                new BigDecimal("900"), true, 1, LocalDate.now(), page);
        assertEquals(1, result.getTotalElements());
    }

    @Test
    void searchRejectsInvertedRentRange() {
        var page = PageRequest.of(0, 10);
        var ex = assertThrows(ResponseStatusException.class, () -> service.search(
                null, null, null, new BigDecimal("900"), new BigDecimal("600"), null, null, null, page));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(listings);
    }

    // ---------- Favoris ----------

    @Test
    void addFavoriteRejectsDuplicate() {
        when(listings.existsByIdAndStatus(id, ListingStatus.APPROVED)).thenReturn(true);
        when(favorites.existsByUserIdAndListingId(owner, id)).thenReturn(true);
        assertThrows(ConflictException.class, () -> service.addFavorite(id, owner));
        verify(favorites, never()).save(any());
    }

    @Test
    void addFavoriteRejectsNonApprovedListing() {
        when(listings.existsByIdAndStatus(id, ListingStatus.APPROVED)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> service.addFavorite(id, owner));
        verify(favorites, never()).save(any());
    }

    @Test
    void addFavoriteSavesEntryForCurrentUser() {
        when(listings.existsByIdAndStatus(id, ListingStatus.APPROVED)).thenReturn(true);
        when(favorites.existsByUserIdAndListingId(owner, id)).thenReturn(false);
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        service.addFavorite(id, owner);
        var captor = ArgumentCaptor.forClass(HousingFavorite.class);
        verify(favorites).save(captor.capture());
        assertEquals(owner, captor.getValue().getUserId());
        assertEquals(listing, captor.getValue().getListing());
    }

    @Test
    void removeFavoriteOnlyDeletesCurrentUsersFavorite() {
        when(listings.existsById(id)).thenReturn(true);
        when(favorites.existsByUserIdAndListingId(owner, id)).thenReturn(true);
        service.removeFavorite(id, owner);
        verify(favorites).deleteByUserIdAndListingId(owner, id);
    }

    @Test
    void removeFavoriteUnknownFavoriteIsNotFound() {
        when(listings.existsById(id)).thenReturn(true);
        when(favorites.existsByUserIdAndListingId(owner, id)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> service.removeFavorite(id, owner));
        verify(favorites, never()).deleteByUserIdAndListingId(any(), any());
    }

    @Test
    void favoriteListOnlyQueriesApprovedListings() {
        var favorite = HousingFavorite.builder().userId(owner).listing(listing).build();
        when(favorites.findByUserIdAndListingStatus(owner, ListingStatus.APPROVED)).thenReturn(List.of(favorite));
        var result = service.favoriteList(owner);
        assertEquals(1, result.size());
        verify(favorites).findByUserIdAndListingStatus(owner, ListingStatus.APPROVED);
        verify(mapper).toResponse(listing);
    }

    // ---------- Modération ----------

    @Test
    void approvePendingListing() {
        listing.setStatus(ListingStatus.PENDING);
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        when(listings.save(any())).thenAnswer(i -> i.getArgument(0));
        service.approve(id);
        assertEquals(ListingStatus.APPROVED, listing.getStatus());
        assertNull(listing.getModerationNote());
    }

    @Test
    void approveRefusesNonPendingListing() {
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        assertThrows(ConflictException.class, () -> service.approve(id));
    }

    @Test
    void rejectRequiresPendingListing() {
        listing.setStatus(ListingStatus.APPROVED);
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        assertThrows(ConflictException.class, () -> service.reject(id, "reason"));
    }

    @Test
    void rejectRequiresNonBlankReason() {
        listing.setStatus(ListingStatus.PENDING);
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        var ex = assertThrows(ResponseStatusException.class, () -> service.reject(id, "   "));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals(ListingStatus.PENDING, listing.getStatus());
    }

    @Test
    void rejectStoresReasonAndStatus() {
        listing.setStatus(ListingStatus.PENDING);
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        when(listings.save(any())).thenAnswer(i -> i.getArgument(0));
        service.reject(id, "  Photos manquantes  ");
        assertEquals(ListingStatus.REJECTED, listing.getStatus());
        assertEquals("Photos manquantes", listing.getModerationNote());
    }

    @Test
    void moderationQueueUsesPendingStatus() {
        var page = PageRequest.of(0, 20);
        when(listings.findByStatus(ListingStatus.PENDING, page)).thenReturn(new PageImpl<>(List.of(listing)));
        assertEquals(1, service.moderationQueue(page).getTotalElements());
        verify(listings).findByStatus(ListingStatus.PENDING, page);
    }

    @Test
    void moderateRemoveOnlyAcceptsApprovedListing() {
        listing.setStatus(ListingStatus.PENDING);
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        assertThrows(ConflictException.class, () -> service.moderateRemove(id, "fraude"));
        assertEquals(ListingStatus.PENDING, listing.getStatus());
    }

    @Test
    void moderateRemoveMarksApprovedListingAsRemoved() {
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        when(listings.save(any())).thenAnswer(i -> i.getArgument(0));
        service.moderateRemove(id, "  Annonce frauduleuse ");
        assertEquals(ListingStatus.REMOVED, listing.getStatus());
        assertEquals("Annonce frauduleuse", listing.getModerationNote());
    }

    // ---------- Photos ----------

    @Test
    void addPhotoUploadsAndStoresMetadata() {
        var file = png("salon.png");
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        when(photos.countByListingId(id)).thenReturn(0L);
        when(storage.upload(eq(id), eq(file))).thenReturn("listings/" + id + "/p1.png");
        when(photos.save(any())).thenAnswer(i -> {
            HousingPhoto p = i.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });
        when(mapper.toPhotoResponse(any())).thenReturn(new PhotoResponse(UUID.randomUUID(), "url", "image/png", 3, null));

        var response = service.addPhoto(id, owner, false, file);

        assertNotNull(response);
        verify(storage).upload(id, file);
        var captor = ArgumentCaptor.forClass(HousingPhoto.class);
        verify(photos).save(captor.capture());
        assertEquals("listings/" + id + "/p1.png", captor.getValue().getObjectKey());
        assertEquals("image/png", captor.getValue().getContentType());
        assertEquals(3L, captor.getValue().getFileSize());
        // Photo ajoutée à une annonce publiée => retour en modération.
        assertEquals(ListingStatus.PENDING, listing.getStatus());
        assertNull(listing.getModerationNote());
    }

    @Test
    void addPhotoKeepsPendingListingPending() {
        listing.setStatus(ListingStatus.PENDING);
        var file = png("salon.png");
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        when(photos.countByListingId(id)).thenReturn(0L);
        when(storage.upload(eq(id), eq(file))).thenReturn("key");
        when(photos.save(any())).thenAnswer(i -> i.getArgument(0));
        service.addPhoto(id, owner, false, file);
        assertEquals(ListingStatus.PENDING, listing.getStatus());
    }

    @Test
    void addPhotoRejectsAnotherOwner() {
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        assertThrows(ForbiddenException.class, () -> service.addPhoto(id, UUID.randomUUID(), false, png("a.png")));
        verifyNoInteractions(storage, photos);
    }

    @Test
    void addPhotoRejectsRemovedListing() {
        listing.setStatus(ListingStatus.REMOVED);
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        assertThrows(ResourceNotFoundException.class, () -> service.addPhoto(id, owner, false, png("a.png")));
        verifyNoInteractions(storage, photos);
    }

    @Test
    void addPhotoEnforcesMaximumNumberOfPhotos() {
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        when(photos.countByListingId(id)).thenReturn((long) HousingService.MAX_PHOTOS_PER_LISTING);
        assertThrows(ConflictException.class, () -> service.addPhoto(id, owner, false, png("a.png")));
        verifyNoInteractions(storage);
        verify(photos, never()).save(any());
    }

    @Test
    void addPhotoCompensatesStorageWhenMetadataSaveFails() {
        var file = png("salon.png");
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        when(photos.countByListingId(id)).thenReturn(0L);
        when(storage.upload(eq(id), eq(file))).thenReturn("key-a-supprimer");
        when(photos.save(any())).thenThrow(new RuntimeException("db down"));
        assertThrows(RuntimeException.class, () -> service.addPhoto(id, owner, false, file));
        verify(storage).delete("key-a-supprimer");
    }

    @Test
    void deletePhotoRemovesFromCollectionAndStorageResetsModeration() {
        var photo = HousingPhoto.builder()
                .id(UUID.randomUUID()).listing(listing).objectKey("listings/x/p1.png")
                .contentType("image/png").fileSize(3).build();
        listing.getPhotos().add(photo);

        when(listings.findById(id)).thenReturn(Optional.of(listing));
        when(photos.findByIdAndListingId(photo.getId(), id)).thenReturn(Optional.of(photo));

        service.deletePhoto(id, photo.getId(), owner, false);

        assertFalse(listing.getPhotos().contains(photo));
        verify(photos).flush();
        verify(storage).delete("listings/x/p1.png");
        assertEquals(ListingStatus.PENDING, listing.getStatus());
        assertNull(listing.getModerationNote());
    }

    @Test
    void deletePhotoUnknownPhotoIsNotFound() {
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        when(photos.findByIdAndListingId(any(), eq(id))).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.deletePhoto(id, UUID.randomUUID(), owner, false));
        verifyNoInteractions(storage);
    }

    @Test
    void deletePhotoRejectsAnotherOwner() {
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        assertThrows(ForbiddenException.class, () -> service.deletePhoto(id, UUID.randomUUID(), UUID.randomUUID(), false));
        verifyNoInteractions(storage, photos);
    }

    @Test
    void deletePhotoRejectsRemovedListing() {
        listing.setStatus(ListingStatus.REMOVED);
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        assertThrows(ResourceNotFoundException.class, () -> service.deletePhoto(id, UUID.randomUUID(), owner, false));
        verifyNoInteractions(storage, photos);
    }

    @Test
    void deletePhotoPropagatesStorageFailure() {
        var photo = HousingPhoto.builder()
                .id(UUID.randomUUID()).listing(listing).objectKey("listings/x/p1.png")
                .contentType("image/png").fileSize(3).build();
        listing.getPhotos().add(photo);
        when(listings.findById(id)).thenReturn(Optional.of(listing));
        when(photos.findByIdAndListingId(photo.getId(), id)).thenReturn(Optional.of(photo));
        org.mockito.Mockito.doThrow(new StorageException("minio down", null)).when(storage).delete("listings/x/p1.png");
        assertThrows(StorageException.class, () -> service.deletePhoto(id, photo.getId(), owner, false));
        // Le statut n'est pas modifié avant l'échec : la transaction sera annulée côté Spring.
        assertEquals(ListingStatus.APPROVED, listing.getStatus());
        verify(photos).flush();
    }
}
