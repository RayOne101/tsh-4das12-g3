package tn.esprit.tsh.marketplace.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "demandes_meuble")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DemandeMeuble {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annonce_id", nullable = false)
    private AnnonceMeuble annonce;

    /** Identifiant Keycloak (claim "sub" du JWT) de l'acheteur / demandeur. */
    @Column(name = "demandeur_id", nullable = false)
    private UUID demandeurId;

    @Column(name = "demandeur_nom", nullable = false)
    private String demandeurNom;

    @Column(name = "prix_propose", precision = 10, scale = 2)
    private BigDecimal prixPropose;

    @Column(nullable = false, length = 1000)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private StatutDemande statut = StatutDemande.EN_ATTENTE;

    @Column(name = "date_creation", nullable = false)
    private LocalDateTime dateCreation;
}
