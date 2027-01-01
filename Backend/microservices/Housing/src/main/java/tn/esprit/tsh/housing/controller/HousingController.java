package tn.esprit.tsh.housing.controller;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import tn.esprit.tsh.housing.dto.*;
import tn.esprit.tsh.housing.entity.ListingType;
import tn.esprit.tsh.housing.service.HousingService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springdoc.core.annotations.ParameterObject;
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/logements")
public class HousingController {
 private final HousingService service;
 public HousingController(HousingService service){this.service=service;}
 @SecurityRequirement(name = "bearerAuth")
 @PostMapping
 public ResponseEntity<ListingResponse> create(
         @AuthenticationPrincipal Jwt jwt,
         @Valid @RequestBody ListingRequest request
 ) {
  return ResponseEntity.status(HttpStatus.CREATED)
          .body(service.create(userId(jwt), request));
 }
 @GetMapping
 public Page<ListingResponse> list(
         @ParameterObject
         @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
         Pageable pageable
 ) {
  return service.list(pageable);
 }
 @GetMapping("/recherche")
 public Page<ListingResponse> search(
         @RequestParam(required = false) String ville,
         @RequestParam(required = false) String quartier,
         @RequestParam(required = false) ListingType type,
         @RequestParam(required = false) BigDecimal loyerMin,
         @RequestParam(required = false) BigDecimal loyerMax,
         @RequestParam(required = false) Boolean meuble,
         @RequestParam(required = false) Integer chambresMin,
         @RequestParam(required = false) LocalDate disponibleAvant,
         @ParameterObject
         @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
         Pageable pageable
 ) {
  return service.search(
          ville, quartier, type, loyerMin, loyerMax,
          meuble, chambresMin, disponibleAvant, pageable
  );
 }
 @GetMapping("/mes-annonces")
 public Page<ListingResponse> mine(
         @AuthenticationPrincipal Jwt jwt,
         @ParameterObject
         @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
         Pageable pageable
 ) {
  return service.mine(userId(jwt), pageable);
 }
 @Operation(summary = "Détail contractuel d'un logement", description = "Retourne les informations nécessaires au préremplissage d'un bail par MS-Contract. Visibilité : annonce APPROVED publique, PENDING/REJECTED propriétaire ou admin, REMOVED admin uniquement.")
 @GetMapping("/{id}") public ListingContractResponse get(@PathVariable UUID id,@AuthenticationPrincipal Jwt jwt){return service.getContractInfo(id,optionalUserId(jwt),isAdmin(jwt));}
 @Operation(summary = "Détail complet d'un logement avec ses photos", description = "Fiche publique sans note de modération. Visibilité : annonce APPROVED publique, PENDING/REJECTED propriétaire ou admin, REMOVED admin uniquement ; sinon 404.")
 @GetMapping("/{id}/details") public ListingDetailResponse details(@PathVariable UUID id,@AuthenticationPrincipal Jwt jwt){return service.getDetail(id,optionalUserId(jwt),isAdmin(jwt));}
 @PutMapping("/{id}") public ListingResponse update(@PathVariable UUID id,@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody ListingRequest request){return service.update(id,userId(jwt),request,isAdmin(jwt));}
 @DeleteMapping("/{id}") public ResponseEntity<Void> remove(@PathVariable UUID id,@AuthenticationPrincipal Jwt jwt){service.remove(id,userId(jwt),isAdmin(jwt));return ResponseEntity.noContent().build();}
 @PostMapping(value="/{id}/photos",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) public ResponseEntity<PhotoResponse> addPhoto(@PathVariable UUID id,@AuthenticationPrincipal Jwt jwt,@RequestParam("file") MultipartFile file){return ResponseEntity.status(HttpStatus.CREATED).body(service.addPhoto(id,userId(jwt),isAdmin(jwt),file));}
 @DeleteMapping("/{id}/photos/{photoId}") public ResponseEntity<Void> deletePhoto(@PathVariable UUID id,@PathVariable UUID photoId,@AuthenticationPrincipal Jwt jwt){service.deletePhoto(id,photoId,userId(jwt),isAdmin(jwt));return ResponseEntity.noContent().build();}
 @PostMapping("/{id}/favori") public ResponseEntity<Void> addFavorite(@PathVariable UUID id,@AuthenticationPrincipal Jwt jwt){service.addFavorite(id,userId(jwt));return ResponseEntity.status(HttpStatus.CREATED).build();}
 @DeleteMapping("/{id}/favori") public ResponseEntity<Void> removeFavorite(@PathVariable UUID id,@AuthenticationPrincipal Jwt jwt){service.removeFavorite(id,userId(jwt));return ResponseEntity.noContent().build();}
 @GetMapping("/favoris") public java.util.List<ListingResponse> favorites(@AuthenticationPrincipal Jwt jwt){return service.favoriteList(userId(jwt));}
 static UUID userId(Jwt jwt){try{return UUID.fromString(jwt.getSubject());}catch(RuntimeException e){throw new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED,"Le sujet du JWT doit être un UUID",e);}}
 static UUID optionalUserId(Jwt jwt){return jwt==null?null:userId(jwt);}
 static boolean isAdmin(Jwt jwt){if(jwt==null)return false;var realm=jwt.getClaimAsMap("realm_access");return realm!=null&&realm.get("roles") instanceof java.util.List<?> roles&&roles.contains("ROLE_ADMIN");}
}
