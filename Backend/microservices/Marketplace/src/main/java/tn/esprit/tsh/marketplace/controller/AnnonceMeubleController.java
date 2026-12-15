package tn.esprit.tsh.marketplace.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.marketplace.dto.AnnonceRequest;
import tn.esprit.tsh.marketplace.dto.AnnonceResponse;
import tn.esprit.tsh.marketplace.entity.CategorieMeuble;
import tn.esprit.tsh.marketplace.entity.EtatMeuble;
import tn.esprit.tsh.marketplace.entity.TypeOffre;
import tn.esprit.tsh.marketplace.service.IAnnonceMeubleService;
import tn.esprit.tsh.marketplace.service.MediaStorageService;

import java.math.BigDecimal;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/meubles/annonces")
@Tag(name = "Annonces meubles", description = "Publication, recherche et gestion des annonces de meubles")
public class AnnonceMeubleController {

    private final IAnnonceMeubleService service;
    private final MediaStorageService mediaStorageService;

    public AnnonceMeubleController(IAnnonceMeubleService service,
                                   MediaStorageService mediaStorageService) {
        this.service = service;
        this.mediaStorageService = mediaStorageService;
    }

    @PostMapping
    @Operation(summary = "Publier une annonce de meuble")
    public ResponseEntity<AnnonceResponse> creer(@AuthenticationPrincipal Jwt jwt,
                                                 @Valid @RequestBody AnnonceRequest dto) {
        AnnonceResponse cree = service.creer(userId(jwt), nomVendeur(jwt), dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(cree);
    }

    @PostMapping(value = "/avec-photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Publier une annonce de meuble avec photo obligatoire (MinIO)")
    public ResponseEntity<AnnonceResponse> creerAvecPhoto(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam("titre") String titre,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam("categorie") CategorieMeuble categorie,
            @RequestParam("typeOffre") TypeOffre typeOffre,
            @RequestParam("etat") EtatMeuble etat,
            @RequestParam(value = "prix", defaultValue = "0") BigDecimal prix,
            @RequestParam("ville") String ville,
            @RequestParam(value = "echangeContre", required = false) String echangeContre,
            @RequestParam("file") MultipartFile fichier) {
        if (titre == null || titre.isBlank() || titre.trim().length() > 150) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Titre obligatoire (150 caracteres max)");
        }
        if (ville == null || ville.isBlank() || ville.trim().length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Gouvernorat / ville obligatoire");
        }
        if (prix == null || prix.compareTo(BigDecimal.ZERO) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le prix doit etre positif ou nul");
        }
        if (description != null && description.length() > 2000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Description trop longue (2000 caracteres max)");
        }
        if (echangeContre != null && echangeContre.trim().length() > 250) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Objet d'echange trop long (250 caracteres max)");
        }
        AnnonceRequest dto = new AnnonceRequest(titre, description, categorie, typeOffre, etat, prix, ville, echangeContre);
        AnnonceResponse cree = service.creerAvecPhoto(userId(jwt), nomVendeur(jwt), dto, fichier);
        return ResponseEntity.status(HttpStatus.CREATED).body(cree);
    }

    @GetMapping
    @Operation(summary = "Lister les annonces actives")
    public ResponseEntity<List<AnnonceResponse>> lister() {
        return ResponseEntity.ok(service.lister());
    }

    @GetMapping("/me")
    @Operation(summary = "Lister mes annonces")
    public ResponseEntity<List<AnnonceResponse>> mesAnnonces(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(service.listerMesAnnonces(userId(jwt)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detail d'une annonce")
    public ResponseEntity<AnnonceResponse> detail(@PathVariable UUID id) {
        return ResponseEntity.ok(service.trouver(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier son annonce")
    public ResponseEntity<AnnonceResponse> modifier(@AuthenticationPrincipal Jwt jwt,
                                                    @PathVariable UUID id,
                                                    @Valid @RequestBody AnnonceRequest dto) {
        return ResponseEntity.ok(service.modifier(id, userId(jwt), dto));
    }

    @PostMapping(value = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Televerser la photo d'une annonce (MinIO)")
    public ResponseEntity<AnnonceResponse> televerserPhoto(@AuthenticationPrincipal Jwt jwt,
                                                           @PathVariable UUID id,
                                                           @RequestParam("file") MultipartFile fichier) {
        UUID uid = userId(jwt);
        service.verifierProprietaire(id, uid);
        String photoUrl = mediaStorageService.uploadPhoto(id, fichier);
        return ResponseEntity.ok(service.mettreAJourPhoto(id, uid, photoUrl));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Retirer une annonce (vendeur ou admin)")
    public ResponseEntity<Void> retirer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        service.retirer(id, userId(jwt), estAdmin(jwt));
        return ResponseEntity.noContent().build();
    }

    /** Le vendeur est toujours deduit du jeton, jamais du corps de la requete. */
    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static String nomVendeur(Jwt jwt) {
        String name = jwt.getClaimAsString("name");
        return name != null && !name.isBlank() ? name : jwt.getClaimAsString("preferred_username");
    }

    private static boolean estAdmin(Jwt jwt) {
        Map<String, Object> realm = jwt.getClaimAsMap("realm_access");
        return realm != null && realm.get("roles") instanceof List<?> roles && roles.contains("ROLE_ADMIN");
    }
}
