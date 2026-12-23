package tn.esprit.tsh.housing.service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import tn.esprit.tsh.housing.dto.ListingRequest;
import tn.esprit.tsh.housing.entity.*;
import tn.esprit.tsh.housing.exception.ConflictException;
import tn.esprit.tsh.housing.exception.ForbiddenException;
import tn.esprit.tsh.housing.exception.ResourceNotFoundException;
import tn.esprit.tsh.housing.mapper.ListingMapper;
import tn.esprit.tsh.housing.repository.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
@ExtendWith(MockitoExtension.class)
class HousingServiceTest {
 @Mock HousingListingRepository listings; @Mock HousingPhotoRepository photos; @Mock HousingFavoriteRepository favorites; @Mock ListingMapper mapper; @Mock MediaStorageService storage;
 HousingService service; UUID owner,id; HousingListing listing;
 @BeforeEach void setup(){service=new HousingService(listings,photos,favorites,mapper,storage);owner=UUID.randomUUID();id=UUID.randomUUID();listing=HousingListing.builder().id(id).ownerId(owner).status(ListingStatus.APPROVED).photos(new ArrayList<>()).build();}
 ListingRequest request(){return new ListingRequest("Studio","Desc","Rue 1","Tunis","Centre",new BigDecimal("600"),true,1,LocalDate.now(),ListingType.STUDIO);}
 @Test void createSetsOwnerAndPending(){when(listings.save(any())).thenAnswer(i->i.getArgument(0));service.create(owner,request());verify(mapper).apply(any(),eq(request()));verify(listings).save(argThat(x->x.getOwnerId().equals(owner)&&x.getStatus()==ListingStatus.PENDING));}
 @Test void updateOwnerResetsModeration(){when(listings.findById(id)).thenReturn(Optional.of(listing));when(listings.save(any())).thenAnswer(i->i.getArgument(0));service.update(id,owner,request(),false);assertEquals(ListingStatus.PENDING,listing.getStatus());}
 @Test void updateRejectsAnotherOwner(){when(listings.findById(id)).thenReturn(Optional.of(listing));assertThrows(ForbiddenException.class,()->service.update(id,UUID.randomUUID(),request(),false));}
 @Test void adminCanUpdate(){when(listings.findById(id)).thenReturn(Optional.of(listing));when(listings.save(any())).thenAnswer(i->i.getArgument(0));assertDoesNotThrow(()->service.update(id,UUID.randomUUID(),request(),true));}
 @Test void removeIsLogicalAndOwnerOnly(){when(listings.findById(id)).thenReturn(Optional.of(listing));service.remove(id,owner,false);assertEquals(ListingStatus.REMOVED,listing.getStatus());verify(listings).save(listing);}
 @Test void publicGetHidesPendingFromOtherUsers(){listing.setStatus(ListingStatus.PENDING);when(listings.findById(id)).thenReturn(Optional.of(listing));assertThrows(ResourceNotFoundException.class,()->service.get(id,UUID.randomUUID(),false));}
 @Test void searchCombinesCriteriaAndReturnsPage(){var page=PageRequest.of(0,10);when(listings.findAll(any(org.springframework.data.jpa.domain.Specification.class),eq(page))).thenReturn(new PageImpl<>(java.util.List.of(listing)));var result=service.search("Tunis","Centre",ListingType.STUDIO,BigDecimal.ZERO,new BigDecimal("900"),true,1,LocalDate.now(),page);assertEquals(1,result.getTotalElements());}
 @Test void addFavoriteRejectsDuplicate(){when(listings.existsByIdAndStatus(id,ListingStatus.APPROVED)).thenReturn(true);when(favorites.existsByUserIdAndListingId(owner,id)).thenReturn(true);assertThrows(ConflictException.class,()->service.addFavorite(id,owner));}
 @Test void removeFavoriteOnlyDeletesCurrentUsersFavorite(){when(listings.existsById(id)).thenReturn(true);when(favorites.existsByUserIdAndListingId(owner,id)).thenReturn(true);service.removeFavorite(id,owner);verify(favorites).deleteByUserIdAndListingId(owner,id);}
 @Test void rejectRequiresPendingListing(){listing.setStatus(ListingStatus.APPROVED);when(listings.findById(id)).thenReturn(Optional.of(listing));assertThrows(ConflictException.class,()->service.reject(id,"reason"));}
}
