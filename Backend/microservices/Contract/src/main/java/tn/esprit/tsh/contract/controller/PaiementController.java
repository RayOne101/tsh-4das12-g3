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
import tn.esprit.tsh.contract.dto.PaiementInitRequest;
import tn.esprit.tsh.contract.dto.PaiementResponse;
import tn.esprit.tsh.contract.dto.PaiementWebhookRequest;
import tn.esprit.tsh.contract.entity.StatutPaiement;
import tn.esprit.tsh.contract.service.IPaiementService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/paiements")
@Tag(name = "Paiements", description = "Paiements en ligne, webhook prestataire et recus PDF")
public class PaiementController {

    private final IPaiementService paiementService;

    public PaiementController(IPaiementService paiementService) {
        this.paiementService = paiementService;
    }

    @PostMapping
    @Operation(summary = "Initier un paiement en ligne (depot ou loyer)")
    @ApiResponse(responseCode = "201", description = "Paiement initie")
    @ApiResponse(responseCode = "400", description = "Requete invalide")
    public ResponseEntity<PaiementResponse> initierPaiement(@AuthenticationPrincipal Jwt jwt,
                                                            @Valid @RequestBody PaiementInitRequest request) {
        PaiementResponse created = paiementService.initierPaiement(
                request,
                JwtUserHelper.extractUserId(jwt),
                JwtUserHelper.isAdmin(jwt)
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    @Operation(summary = "Consulter l'historique des paiements (locataire ou proprietaire)")
    @ApiResponse(responseCode = "200", description = "Historique des paiements")
    public ResponseEntity<List<PaiementResponse>> listerHistorique(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) UUID contratId) {
        return ResponseEntity.ok(paiementService.listerHistoriquePaiements(
                JwtUserHelper.extractUserId(jwt),
                contratId,
                JwtUserHelper.isAdmin(jwt)
        ));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter le statut d'une transaction")
    @ApiResponse(responseCode = "200", description = "Transaction trouvee")
    @ApiResponse(responseCode = "404", description = "Transaction introuvable")
    public ResponseEntity<PaiementResponse> getPaiement(@AuthenticationPrincipal Jwt jwt,
                                                        @PathVariable UUID id) {
        return ResponseEntity.ok(paiementService.getPaiement(
                id,
                JwtUserHelper.extractUserId(jwt),
                JwtUserHelper.isAdmin(jwt)
        ));
    }

    @PostMapping("/{id}/simulation")
    public PaiementResponse simuler(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                     @RequestParam StatutPaiement resultat) {
        return paiementService.simuler(id, JwtUserHelper.extractUserId(jwt), resultat);
    }

    @PostMapping("/{id}/actualiser")
    public PaiementResponse actualiser(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return paiementService.actualiserPrestataire(id, JwtUserHelper.extractUserId(jwt));
    }

    @PostMapping("/stripe/webhook")
    public ResponseEntity<Void> stripe(@RequestBody String payload,
            @RequestHeader("Stripe-Signature") String signature) {
        paiementService.notifierStripe(payload, signature);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/konnect/webhook")
    public ResponseEntity<Void> konnect(@RequestParam("payment_ref") String reference) {
        paiementService.notifierKonnect(reference);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/webhook")
    @Operation(summary = "Webhook idempotent de confirmation du prestataire de paiement")
    @ApiResponse(responseCode = "200", description = "Notification webhook traitee")
    @ApiResponse(responseCode = "403", description = "Signature webhook invalide")
    public ResponseEntity<PaiementResponse> webhook(
            @RequestHeader(value = "X-Webhook-Secret", required = false) String webhookSecret,
            @Valid @RequestBody PaiementWebhookRequest request) {
        return ResponseEntity.ok(paiementService.traiterWebhook(request, webhookSecret));
    }

    @GetMapping(value = "/{id}/recu", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Telecharger le recu de paiement PDF")
    @ApiResponse(responseCode = "200", description = "Recu PDF renvoye")
    @ApiResponse(responseCode = "404", description = "Paiement ou recu introuvable")
    public ResponseEntity<byte[]> telechargerRecu(@AuthenticationPrincipal Jwt jwt,
                                                  @PathVariable UUID id) {
        byte[] pdfBytes = paiementService.telechargerRecuPdf(
                id,
                JwtUserHelper.extractUserId(jwt),
                JwtUserHelper.isAdmin(jwt)
        );
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("recu-" + id + ".pdf")
                .build());
        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }
}
