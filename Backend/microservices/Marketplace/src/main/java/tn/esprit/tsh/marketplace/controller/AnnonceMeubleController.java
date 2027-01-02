
package tn.esprit.tsh.marketplace.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.marketplace.client.UserClient;
import tn.esprit.tsh.marketplace.dto.AnnonceRequest;
import tn.esprit.tsh.marketplace.dto.AnnonceResponse;
import tn.esprit.tsh.marketplace.dto.StatutRequest;
import tn.esprit.tsh.marketplace.dto.UserProfileDto;
import tn.esprit.tsh.marketplace.entity.CategorieMeuble;
import tn.esprit.tsh.marketplace.entity.EtatMeuble;
import tn.esprit.tsh.marketplace.entity.TypeOffre;
import tn.esprit.tsh.marketplace.service.IAnnonceMeubleService;
import tn.esprit.tsh.marketplace.service.MediaStorageService;
import tn.esprit.tsh.marketplace.service.UserEventConsumer;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/meubles/annonces")
@Tag(name = "Annonces meubles", description = "Publication, recherche et gestion des annonces de meubles")
@ApiResponse(responseCode = "401", description = "Jeton JWT manquant ou invalide")
public class AnnonceMeubleController {

    private final IAnnonceMeubleService service;
    private final MediaStorageService mediaStorageService;
    private final UserClient userClient;
    private final UserEventConsumer userEventConsumer;

    public AnnonceMeubleController(IAnnonceMeubleService service,
            MediaStorageService mediaStorageService,
            UserClient userClient,
            UserEventConsumer userEventConsumer) {
        this.service = service;
        this.mediaStorageService = mediaStorageService;
        this.userClient = userClient;
        this.userEventConsumer = userEventConsumer;
    }

    @PostMapping
    @Operation(summary = "Publier une annonce de meuble")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Annonce creee"),
            @ApiResponse(responseCode = "400", description = "Donnees invalides (validation / echangeContre manquant)")
    })
    public ResponseEntity<AnnonceResponse> creer(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AnnonceRequest dto) {
        AnnonceResponse cree = service.creer(JwtUtils.userId(jwt), JwtUtils.nomUtilisateur(jwt), dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(cree);
    }

    @PostMapping(value = "/avec-photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Publier une annonce de meuble avec photo obligatoire (MinIO)")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Annonce creee et photo stockee dans MinIO"),
            @ApiResponse(responseCode = "400", description = "Champs ou fichier image invalides (>2 Mo / format non supporte)"),
            @ApiResponse(responseCode = "502", description = "Stockage MinIO indisponible")
    })
    public ResponseEntity<AnnonceResponse> creerAvecPhoto(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam("titre") String titre,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam("categorie") CategorieMeuble categorie,
            @RequestParam("typeOffre") TypeOffre typeOffre,
            @RequestParam("etat") EtatMeuble etat,
            @RequestParam(value = "prix", required = false) BigDecimal prix,
            @RequestParam("ville") String ville,
            @RequestParam(value = "echangeContre", required = false) String echangeContre,
            @RequestParam("file") MultipartFile fichier) {
        if (titre == null || titre.isBlank() || titre.trim().length() > 150) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Titre obligatoire (150 caracteres max)");
        }
        if (ville == null || ville.isBlank() || ville.trim().length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Gouvernorat / ville obligatoire");
        }
        if (typeOffre == TypeOffre.VENTE && prix == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le prix est obligatoire pour une vente");
        }
        BigDecimal prixEffectif = (typeOffre == TypeOffre.DON || prix == null) ? BigDecimal.ZERO : prix;
        if (prixEffectif.compareTo(BigDecimal.ZERO) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le prix doit etre positif ou nul");
        }
        if (description != null && description.length() > 2000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Description trop longue (2000 caracteres max)");
        }
        if (echangeContre != null && echangeContre.trim().length() > 250) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Objet d'echange trop long (250 caracteres max)");
        }
        AnnonceRequest dto = new AnnonceRequest(titre, description, categorie, typeOffre, etat, prixEffectif, ville,
                echangeContre);
        AnnonceResponse cree = service.creerAvecPhoto(JwtUtils.userId(jwt), JwtUtils.nomUtilisateur(jwt), dto, fichier);
        return ResponseEntity.status(HttpStatus.CREATED).body(cree);
    }

    @GetMapping
    @Operation(summary = "Lister les annonces actives (avec filtres optionnels)")
    public ResponseEntity<List<AnnonceResponse>> lister(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) CategorieMeuble categorie,
            @RequestParam(required = false) TypeOffre typeOffre,
            @RequestParam(required = false) EtatMeuble etat,
            @RequestParam(required = false) String ville,
            @RequestParam(required = false) BigDecimal prixMax) {
        boolean sansFiltre = (q == null || q.isBlank())
                && categorie == null && typeOffre == null && etat == null
                && (ville == null || ville.isBlank()) && prixMax == null;
        if (sansFiltre) {
            return ResponseEntity.ok(service.lister());
        }
        return ResponseEntity.ok(service.listerFiltrees(q, categorie, typeOffre, etat, ville, prixMax));
    }

    @GetMapping("/recherche")
    @Operation(summary = "Rechercher les annonces actives avec filtres et pagination")
    public ResponseEntity<Page<AnnonceResponse>> rechercher(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) CategorieMeuble categorie,
            @RequestParam(required = false) TypeOffre typeOffre,
            @RequestParam(required = false) EtatMeuble etat,
            @RequestParam(required = false) String ville,
            @RequestParam(required = false) BigDecimal prixMax,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size,
            @RequestParam(defaultValue = "recent") String tri) {
        Sort sort = switch (tri) {
            case "prixAsc" -> Sort.by(Sort.Direction.ASC, "prix");
            case "prixDesc" -> Sort.by(Sort.Direction.DESC, "prix");
            default -> Sort.by(Sort.Direction.DESC, "datePublication");
        };
        int safeSize = Math.min(Math.max(size, 1), 50);
        Pageable pageable = PageRequest.of(Math.max(page, 0), safeSize, sort);
        return ResponseEntity.ok(service.rechercher(q, categorie, typeOffre, etat, ville, prixMax, pageable));
    }

    @GetMapping("/me")
    @Operation(summary = "Lister mes annonces")
    public ResponseEntity<List<AnnonceResponse>> mesAnnonces(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(service.listerMesAnnonces(JwtUtils.userId(jwt)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detail d'une annonce")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Annonce trouvee"),
            @ApiResponse(responseCode = "404", description = "Annonce introuvable ou retiree")
    })
    public ResponseEntity<AnnonceResponse> detail(@PathVariable UUID id) {
        return ResponseEntity.ok(service.trouver(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier son annonce")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Annonce modifiee"),
            @ApiResponse(responseCode = "400", description = "Donnees invalides"),
            @ApiResponse(responseCode = "403", description = "Interdit : seul le vendeur peut modifier"),
            @ApiResponse(responseCode = "404", description = "Annonce introuvable")
    })
    public ResponseEntity<AnnonceResponse> modifier(@AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody AnnonceRequest dto) {
        return ResponseEntity.ok(service.modifier(id, JwtUtils.userId(jwt), dto));
    }

    @PatchMapping("/{id}/statut")
    @Operation(summary = "Changer le statut d'une annonce (ACTIVE, RESERVEE, VENDUE)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Statut mis a jour"),
            @ApiResponse(responseCode = "400", description = "Statut invalide"),
            @ApiResponse(responseCode = "403", description = "Interdit : seul le vendeur peut changer le statut"),
            @ApiResponse(responseCode = "404", description = "Annonce introuvable")
    })
    public ResponseEntity<AnnonceResponse> changerStatut(@AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody StatutRequest dto) {
        return ResponseEntity.ok(service.changerStatut(id, JwtUtils.userId(jwt), dto.statut()));
    }

    @PostMapping(value = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Televerser la photo d'une annonce (MinIO)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Photo mise a jour"),
            @ApiResponse(responseCode = "400", description = "Image invalide"),
            @ApiResponse(responseCode = "403", description = "Interdit : seul le vendeur peut modifier la photo"),
            @ApiResponse(responseCode = "404", description = "Annonce introuvable")
    })
    public ResponseEntity<AnnonceResponse> televerserPhoto(@AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile fichier) {
        UUID uid = JwtUtils.userId(jwt);
        service.verifierProprietaire(id, uid);
        String photoUrl = mediaStorageService.uploadPhoto(id, fichier);
        return ResponseEntity.ok(service.mettreAJourPhoto(id, uid, photoUrl));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Retirer une annonce (vendeur ou admin)")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Annonce retiree (suppression logique)"),
            @ApiResponse(responseCode = "403", description = "Interdit : vendeur ou ROLE_ADMIN requis"),
            @ApiResponse(responseCode = "404", description = "Annonce introuvable")
    })
    public ResponseEntity<Void> retirer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        service.retirer(id, JwtUtils.userId(jwt), JwtUtils.estAdmin(jwt));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/vendeur/me")
    @Operation(summary = "Profil vendeur recupere en synchrone depuis le microservice User (OpenFeign)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profil recupere depuis User"),
            @ApiResponse(responseCode = "503", description = "Microservice User indisponible")
    })
    public ResponseEntity<UserProfileDto> profilVendeurSync() {
        try {
            return ResponseEntity.ok(userClient.getMonProfil());
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Microservice User indisponible : " + e.getMessage(), e);
        }
    }

    @GetMapping("/events/user")
    @Operation(summary = "Derniers evenements Kafka recus depuis le microservice User (topic user-events)")
    public ResponseEntity<List<String>> evenementsUserRecus() {
        return ResponseEntity.ok(userEventConsumer.getDerniersEvenements());
    }
}
