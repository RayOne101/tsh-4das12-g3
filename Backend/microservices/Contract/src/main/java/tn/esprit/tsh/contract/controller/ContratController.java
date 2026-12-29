package tn.esprit.tsh.contract.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tn.esprit.tsh.contract.dto.ContratCreateRequest;
import tn.esprit.tsh.contract.dto.ContratResponse;
import tn.esprit.tsh.contract.service.IContratService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/contrats")
@Tag(name = "Contrats", description = "Gestion des baux numeriques et generation/telechargement PDF")
public class ContratController {

    private final IContratService contratService;

    public ContratController(IContratService contratService) {
        this.contratService = contratService;
    }

    @PostMapping
    @Operation(summary = "Creer les donnees contractuelles de location")
    @ApiResponse(responseCode = "201", description = "Contrat cree")
    @ApiResponse(responseCode = "400", description = "Donnees contractuelles invalides")
    public ResponseEntity<ContratResponse> creerContrat(@AuthenticationPrincipal Jwt jwt,
                                                        @Valid @RequestBody ContratCreateRequest request) {
        ContratResponse created = contratService.creerContrat(
                request,
                JwtUserHelper.extractUserId(jwt),
                JwtUserHelper.isAdmin(jwt)
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    @Operation(summary = "Lister ses contrats (locataire ou proprietaire)")
    @ApiResponse(responseCode = "200", description = "Liste des contrats")
    public ResponseEntity<List<ContratResponse>> listerMesContrats(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(contratService.listerMesContrats(JwtUserHelper.extractUserId(jwt)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un contrat par identifiant")
    @ApiResponse(responseCode = "200", description = "Contrat trouve")
    @ApiResponse(responseCode = "404", description = "Contrat introuvable")
    public ResponseEntity<ContratResponse> getContrat(@AuthenticationPrincipal Jwt jwt,
                                                      @PathVariable UUID id) {
        return ResponseEntity.ok(contratService.getContrat(
                id,
                JwtUserHelper.extractUserId(jwt),
                JwtUserHelper.isAdmin(jwt)
        ));
    }

    @PostMapping("/{id}/generer-pdf")
    @Operation(summary = "Approuver le bail en tant que propriétaire et archiver le PDF")
    @ApiResponse(responseCode = "200", description = "PDF genere et archive")
    @ApiResponse(responseCode = "404", description = "Contrat introuvable")
    public ResponseEntity<ContratResponse> genererPdf(@AuthenticationPrincipal Jwt jwt,
                                                      @PathVariable UUID id) {
        return ResponseEntity.ok(contratService.genererEtArchiverPdf(
                id,
                JwtUserHelper.extractUserId(jwt),
                JwtUserHelper.isAdmin(jwt)
        ));
    }

    @PostMapping("/{id}/resilier")
    public ContratResponse resilier(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return contratService.terminer(id, JwtUserHelper.extractUserId(jwt), false);
    }

    @PostMapping("/{id}/cloturer")
    public ContratResponse cloturer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return contratService.terminer(id, JwtUserHelper.extractUserId(jwt), true);
    }

    @GetMapping(value = "/{id}/document", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Telecharger le contrat de bail PDF")
    @ApiResponse(responseCode = "200", description = "Document PDF renvoye")
    @ApiResponse(responseCode = "404", description = "Contrat ou document PDF introuvable")
    public ResponseEntity<byte[]> telechargerDocument(@AuthenticationPrincipal Jwt jwt,
                                                      @PathVariable UUID id) {
        byte[] pdfBytes = contratService.telechargerDocumentPdf(
                id,
                JwtUserHelper.extractUserId(jwt),
                JwtUserHelper.isAdmin(jwt)
        );
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("contrat-" + id + ".pdf")
                .build());
        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }
}
