package tn.esprit.tsh.housing.service;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.housing.dto.*;
import tn.esprit.tsh.housing.entity.*;
import tn.esprit.tsh.housing.exception.*;
import tn.esprit.tsh.housing.mapper.ListingMapper;
import tn.esprit.tsh.housing.repository.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
@Service
public class HousingService {
 private final HousingListingRepository listings; private final HousingPhotoRepository photos; private final HousingFavoriteRepository favorites; private final ListingMapper mapper; private final MediaStorageService storage;
 public HousingService(HousingListingRepository listings,HousingPhotoRepository photos,HousingFavoriteRepository favorites,ListingMapper mapper,MediaStorageService storage){this.listings=listings;this.photos=photos;this.favorites=favorites;this.mapper=mapper;this.storage=storage;}
 @Transactional public ListingResponse create(UUID owner,ListingRequest request){var entity=new HousingListing();entity.setOwnerId(owner);entity.setStatus(ListingStatus.PENDING);mapper.apply(entity,request);return mapper.toResponse(listings.save(entity));}
 @Transactional(readOnly=true) public Page<ListingResponse> list(Pageable pageable){return listings.findByStatus(ListingStatus.APPROVED,pageable).map(mapper::toResponse);}
 @Transactional(readOnly=true) public Page<ListingResponse> search(String city,String district,ListingType type,BigDecimal min,BigDecimal max,Boolean furnished,Integer bedrooms,LocalDate availableBy,Pageable pageable){if(min!=null&&max!=null&&min.compareTo(max)>0)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Le loyer minimum ne peut pas dépasser le maximum");return listings.findAll(ListingSpecifications.publicSearch(city,district,type,min,max,furnished,bedrooms,availableBy),pageable).map(mapper::toResponse);}
 @Transactional(readOnly=true) public ListingResponse get(UUID id,UUID viewer,boolean admin){var e=find(id);if(e.getStatus()!=ListingStatus.APPROVED&&!admin&&(viewer==null||!e.getOwnerId().equals(viewer)))throw new ResourceNotFoundException("Logement introuvable: "+id);return mapper.toResponse(e);}
 @Transactional(readOnly=true) public Page<ListingResponse> mine(UUID owner,Pageable page){return listings.findByOwnerId(owner,page).map(mapper::toResponse);}
 @Transactional public ListingResponse update(UUID id,UUID owner,ListingRequest request,boolean admin){var e=find(id);if(!admin&&!e.getOwnerId().equals(owner))throw new ForbiddenException("Vous ne pouvez modifier que vos propres annonces");if(e.getStatus()==ListingStatus.REMOVED)throw new ResourceNotFoundException("Annonce retirée: "+id);mapper.apply(e,request);e.setStatus(ListingStatus.PENDING);e.setModerationNote(null);return mapper.toResponse(listings.save(e));}
 @Transactional public void remove(UUID id,UUID owner,boolean admin){var e=find(id);if(!admin&&!e.getOwnerId().equals(owner))throw new ForbiddenException("Vous ne pouvez retirer que vos propres annonces");if(e.getStatus()==ListingStatus.REMOVED)throw new ConflictException("Annonce déjà retirée");e.setStatus(ListingStatus.REMOVED);listings.save(e);}
 @Transactional public PhotoResponse addPhoto(UUID id,UUID owner,boolean admin,MultipartFile file){var e=find(id);assertOwner(e,owner,admin);if(e.getStatus()==ListingStatus.REMOVED)throw new ResourceNotFoundException("Annonce retirée: "+id);String key=storage.upload(id,file);try{var p=photos.save(HousingPhoto.builder().listing(e).objectKey(key).contentType(file.getContentType()).fileSize(file.getSize()).build());return mapper.toPhotoResponse(p);}catch(RuntimeException ex){storage.delete(key);throw ex;}}
 @Transactional public void deletePhoto(UUID id,UUID photoId,UUID owner,boolean admin){var e=find(id);assertOwner(e,owner,admin);var p=photos.findByIdAndListingId(photoId,id).orElseThrow(()->new ResourceNotFoundException("Photo introuvable: "+photoId));storage.delete(p.getObjectKey());photos.delete(p);}
 @Transactional public void addFavorite(UUID id,UUID user){if(!listings.existsByIdAndStatus(id,ListingStatus.APPROVED))throw new ResourceNotFoundException("Logement publié introuvable: "+id);if(favorites.existsByUserIdAndListingId(user,id))throw new ConflictException("Logement déjà dans vos favoris");favorites.save(HousingFavorite.builder().userId(user).listing(find(id)).build());}
 @Transactional public void removeFavorite(UUID id,UUID user){if(!listings.existsById(id))throw new ResourceNotFoundException("Logement introuvable: "+id);if(!favorites.existsByUserIdAndListingId(user,id))throw new ResourceNotFoundException("Favori introuvable");favorites.deleteByUserIdAndListingId(user,id);}
 @Transactional(readOnly=true) public List<ListingResponse> favoriteList(UUID user){return favorites.findByUserIdOrderByCreatedAtDesc(user).stream().map(f->mapper.toResponse(f.getListing())).toList();}
 @Transactional(readOnly=true) public Page<ListingResponse> moderationQueue(Pageable page){return listings.findAll((r,q,cb)->cb.equal(r.get("status"),ListingStatus.PENDING),page).map(mapper::toResponse);}
 @Transactional public ListingResponse approve(UUID id){var e=pending(id);e.setStatus(ListingStatus.APPROVED);e.setModerationNote(null);return mapper.toResponse(listings.save(e));}
 @Transactional public ListingResponse reject(UUID id,String note){var e=pending(id);if(note==null||note.isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Un motif de refus est obligatoire");e.setStatus(ListingStatus.REJECTED);e.setModerationNote(note.trim());return mapper.toResponse(listings.save(e));}
 @Transactional public ListingResponse moderateRemove(UUID id,String note){var e=find(id);if(e.getStatus()!=ListingStatus.APPROVED)throw new ConflictException("Seule une annonce publiée peut être retirée par modération");e.setStatus(ListingStatus.REMOVED);e.setModerationNote(note==null?null:note.trim());return mapper.toResponse(listings.save(e));}
 private HousingListing pending(UUID id){var e=find(id);if(e.getStatus()!=ListingStatus.PENDING)throw new ConflictException("Seules les annonces en attente peuvent être modérées");return e;}
 private HousingListing find(UUID id){return listings.findById(id).orElseThrow(()->new ResourceNotFoundException("Logement introuvable: "+id));}
 private static void assertOwner(HousingListing e,UUID owner,boolean admin){if(!admin&&!e.getOwnerId().equals(owner))throw new ForbiddenException("Vous ne pouvez gérer que les photos de vos annonces");}
}
