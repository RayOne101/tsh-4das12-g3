package tn.esprit.tsh.marketplace.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tn.esprit.tsh.marketplace.dto.PaiementRequest;
import tn.esprit.tsh.marketplace.dto.PaiementResponse;
import tn.esprit.tsh.marketplace.entity.StatutPaiement;
import tn.esprit.tsh.marketplace.service.IPaiementMeubleService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/meubles")
@Tag(name = "Paiements meubles", description = "Processus de paiement simule pour les meubles en vente")
@ApiResponse(responseCode = "401", description = "Jeton JWT manquant ou invalide")
public class PaiementMeubleController {

    private final IPaiementMeubleService service;

    public PaiementMeubleController(IPaiementMeubleService service) {
        this.service = service;
    }

    @PostMapping("/annonces/{annonceId}/payer")
    @Operation(summary = "Payer un meuble en vente (simulation sans Stripe)")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Paiement valide (PAYE ou EN_ATTENTE_LIVRAISON)"),
            @ApiResponse(responseCode = "400", description = "Annonce non VENTE, non ACTIVE, auto-achat ou format carte invalide"),
            @ApiResponse(responseCode = "402", description = "Paiement refuse (carte expiree ou Luhn invalide, statut ECHOU)"),
            @ApiResponse(responseCode = "404", description = "Annonce introuvable")
    })
    public ResponseEntity<PaiementResponse> payer(@AuthenticationPrincipal Jwt jwt,
                                                  @PathVariable UUID annonceId,
                                                  @Valid @RequestBody PaiementRequest dto) {
        PaiementResponse res = service.payer(
                annonceId, JwtUtils.userId(jwt), JwtUtils.nomUtilisateur(jwt), dto);
        if (res.statut() == StatutPaiement.ECHOU) {
            return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED).body(res);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(res);
    }

    @GetMapping("/paiements/achats")
    @Operation(summary = "Historique de mes achats et recus")
    public ResponseEntity<List<PaiementResponse>> mesAchats(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(service.listerAchats(JwtUtils.userId(jwt)));
    }

    @GetMapping("/paiements/ventes")
    @Operation(summary = "Historique de mes ventes encaissees")
    public ResponseEntity<List<PaiementResponse>> mesVentes(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(service.listerVentes(JwtUtils.userId(jwt)));
    }
}
