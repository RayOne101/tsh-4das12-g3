package tn.esprit.tsh.housing.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.housing.dto.ListingContractResponse;
import tn.esprit.tsh.housing.dto.ListingDetailResponse;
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
import tn.esprit.tsh.housing.mapper.ListingMapper;
import tn.esprit.tsh.housing.repository.HousingFavoriteRepository;
import tn.esprit.tsh.housing.repository.HousingListingRepository;
import tn.esprit.tsh.housing.repository.HousingPhotoRepository;
import tn.esprit.tsh.housing.repository.ListingSpecifications;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class HousingService {

    /** Même limite que l'assistant de dépôt côté frontend : 6 photos par annonce. */
    public static final int MAX_PHOTOS_PER_LISTING = 6;

    private final HousingListingRepository listings;
    private final HousingPhotoRepository photos;
    private final HousingFavoriteRepository favorites;
    private final ListingMapper mapper;
    private final MediaStorageService storage;

    public HousingService(
            HousingListingRepository listings,
            HousingPhotoRepository photos,
            HousingFavoriteRepository favorites,
            ListingMapper mapper,
            MediaStorageService storage
    ) {
        this.listings = listings;
        this.photos = photos;
        this.favorites = favorites;
        this.mapper = mapper;
        this.storage = storage;
    }

    @Transactional
    public ListingResponse create(UUID owner, ListingRequest request) {
        var entity = new HousingListing();
        entity.setOwnerId(owner);
        entity.setStatus(ListingStatus.PENDING);
        mapper.apply(entity, request);
        return mapper.toResponse(listings.save(entity));
    }

    @Transactional(readOnly = true)
    public Page<ListingResponse> list(Pageable pageable) {
        return listings.findByStatus(ListingStatus.APPROVED, pageable).map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<ListingResponse> search(
            String city,
            String district,
            ListingType type,
            BigDecimal min,
            BigDecimal max,
            Boolean furnished,
            Integer bedrooms,
            LocalDate availableBy,
            Pageable pageable
    ) {
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le loyer minimum ne peut pas dépasser le maximum");
        }
        return listings.findAll(
                ListingSpecifications.publicSearch(city, district, type, min, max, furnished, bedrooms, availableBy),
                pageable
        ).map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public ListingResponse get(UUID id, UUID viewer, boolean admin) {
        return mapper.toResponse(findVisible(id, viewer, admin));
    }

    /** Détail contractuel consommé par MS-Contract pour préremplir un bail et son PDF. */
    @Transactional(readOnly = true)
    public ListingContractResponse getContractInfo(UUID id, UUID viewer, boolean admin) {
        return mapper.toContractResponse(findVisible(id, viewer, admin));
    }

    /** Détail complet de la fiche publique (photos incluses, sans note de modération). */
    @Transactional(readOnly = true)
    public ListingDetailResponse getDetail(UUID id, UUID viewer, boolean admin) {
        return mapper.toDetailResponse(findVisible(id, viewer, admin));
    }

    private HousingListing findVisible(UUID id, UUID viewer, boolean admin) {
        var entity = find(id);
        if (entity.getStatus() == ListingStatus.REMOVED) {
            // Une annonce supprimée logiquement n'est plus consultable que par la modération.
            if (!admin) {
                throw new ResourceNotFoundException("Logement introuvable: " + id);
            }
        } else if (entity.getStatus() != ListingStatus.APPROVED && !admin
                && (viewer == null || !entity.getOwnerId().equals(viewer))) {
            throw new ResourceNotFoundException("Logement introuvable: " + id);
        }
        return entity;
    }

    /** Annonces du propriétaire, hors suppressions logiques (REMOVED). */
    @Transactional(readOnly = true)
    public Page<ListingResponse> mine(UUID owner, Pageable page) {
        return listings.findByOwnerIdAndStatusNot(owner, ListingStatus.REMOVED, page).map(mapper::toResponse);
    }

    @Transactional
    public ListingResponse update(UUID id, UUID owner, ListingRequest request, boolean admin) {
        var entity = find(id);
        assertOwner(entity, owner, admin, "Vous ne pouvez modifier que vos propres annonces");
        if (entity.getStatus() == ListingStatus.REMOVED) {
            throw new ResourceNotFoundException("Annonce retirée: " + id);
        }
        mapper.apply(entity, request);
        entity.setStatus(ListingStatus.PENDING);
        entity.setModerationNote(null);
        return mapper.toResponse(listings.save(entity));
    }

    @Transactional
    public void remove(UUID id, UUID owner, boolean admin) {
        var entity = find(id);
        assertOwner(entity, owner, admin, "Vous ne pouvez retirer que vos propres annonces");
        if (entity.getStatus() == ListingStatus.REMOVED) {
            throw new ConflictException("Annonce déjà retirée");
        }
        entity.setStatus(ListingStatus.REMOVED);
        listings.save(entity);
    }

    @Transactional
    public PhotoResponse addPhoto(UUID id, UUID owner, boolean admin, MultipartFile file) {
        var entity = find(id);
        assertOwner(entity, owner, admin, "Vous ne pouvez gérer que les photos de vos annonces");
        if (entity.getStatus() == ListingStatus.REMOVED) {
            throw new ResourceNotFoundException("Annonce retirée: " + id);
        }
        if (photos.countByListingId(id) >= MAX_PHOTOS_PER_LISTING) {
            throw new ConflictException("Limite de " + MAX_PHOTOS_PER_LISTING + " photos par annonce atteinte");
        }
        String key = storage.upload(id, file);
        try {
            var photo = photos.save(HousingPhoto.builder()
                    .listing(entity)
                    .objectKey(key)
                    .contentType(file.getContentType())
                    .fileSize(file.getSize())
                    .build());
            // Toute photo ajoutée à une annonce publiée/refusée repasse l'annonce en modération.
            resetToPendingIfNeeded(entity);
            return mapper.toPhotoResponse(photo);
        } catch (RuntimeException ex) {
            // Compensation : ne pas laisser d'objet orphelin dans MinIO si la métadonnée n'a pas été enregistrée.
            storage.delete(key);
            throw ex;
        }
    }

    @Transactional
    public void deletePhoto(UUID id, UUID photoId, UUID owner, boolean admin) {
        var entity = find(id);
        assertOwner(entity, owner, admin, "Vous ne pouvez gérer que les photos de vos annonces");
        if (entity.getStatus() == ListingStatus.REMOVED) {
            throw new ResourceNotFoundException("Annonce retirée: " + id);
        }
        var photo = photos.findByIdAndListingId(photoId, id)
                .orElseThrow(() -> new ResourceNotFoundException("Photo introuvable: " + photoId));
        // Retirer de la collection (orphanRemoval) puis flusher avant de toucher au stockage :
        // si MinIO échoue, l'exception annule la transaction et PostgreSQL reste cohérent.
        entity.getPhotos().remove(photo);
        photos.flush();
        storage.delete(photo.getObjectKey());
        // Retirer une photo d'une annonce publiée/refusée repasse l'annonce en modération.
        resetToPendingIfNeeded(entity);
    }

    @Transactional
    public void addFavorite(UUID id, UUID user) {
        if (!listings.existsByIdAndStatus(id, ListingStatus.APPROVED)) {
            throw new ResourceNotFoundException("Logement publié introuvable: " + id);
        }
        if (favorites.existsByUserIdAndListingId(user, id)) {
            throw new ConflictException("Logement déjà dans vos favoris");
        }
        favorites.save(HousingFavorite.builder().userId(user).listing(find(id)).build());
    }

    @Transactional
    public void removeFavorite(UUID id, UUID user) {
        if (!listings.existsById(id)) {
            throw new ResourceNotFoundException("Logement introuvable: " + id);
        }
        if (!favorites.existsByUserIdAndListingId(user, id)) {
            throw new ResourceNotFoundException("Favori introuvable");
        }
        favorites.deleteByUserIdAndListingId(user, id);
    }

    /**
     * Favoris de l'utilisateur courant, limités aux annonces encore publiées :
     * une annonce retirée, refusée ou repassée en modération ne doit plus apparaître.
     */
    @Transactional(readOnly = true)
    public List<ListingResponse> favoriteList(UUID user) {
        return favorites.findByUserIdAndListingStatus(user, ListingStatus.APPROVED).stream()
                .map(favorite -> mapper.toResponse(favorite.getListing()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<ListingResponse> moderationQueue(Pageable page) {
        return listings.findByStatus(ListingStatus.PENDING, page).map(mapper::toResponse);
    }

    @Transactional
    public ListingResponse approve(UUID id) {
        var entity = pending(id);
        entity.setStatus(ListingStatus.APPROVED);
        entity.setModerationNote(null);
        return mapper.toResponse(listings.save(entity));
    }

    @Transactional
    public ListingResponse reject(UUID id, String note) {
        var entity = pending(id);
        if (note == null || note.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Un motif de refus est obligatoire");
        }
        entity.setStatus(ListingStatus.REJECTED);
        entity.setModerationNote(note.trim());
        return mapper.toResponse(listings.save(entity));
    }

    @Transactional
    public ListingResponse moderateRemove(UUID id, String note) {
        var entity = find(id);
        if (entity.getStatus() != ListingStatus.APPROVED) {
            throw new ConflictException("Seule une annonce publiée peut être retirée par modération");
        }
        String cleanNote = note == null ? null : note.trim();
        entity.setStatus(ListingStatus.REMOVED);
        entity.setModerationNote(cleanNote == null || cleanNote.isEmpty() ? null : cleanNote);
        return mapper.toResponse(listings.save(entity));
    }

    private HousingListing pending(UUID id) {
        var entity = find(id);
        if (entity.getStatus() != ListingStatus.PENDING) {
            throw new ConflictException("Seules les annonces en attente peuvent être modérées");
        }
        return entity;
    }

    private void resetToPendingIfNeeded(HousingListing entity) {
        // Entité gérée dans la transaction : le dirty checking persiste le changement au commit.
        if (entity.getStatus() != ListingStatus.PENDING) {
            entity.setStatus(ListingStatus.PENDING);
            entity.setModerationNote(null);
        }
    }

    private HousingListing find(UUID id) {
        return listings.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Logement introuvable: " + id));
    }

    private static void assertOwner(HousingListing entity, UUID owner, boolean admin, String message) {
        if (!admin && !entity.getOwnerId().equals(owner)) {
            throw new ForbiddenException(message);
        }
    }
}
