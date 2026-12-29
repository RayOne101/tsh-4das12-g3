package tn.esprit.tsh.marketplace.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "paiements_meuble")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaiementMeuble {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annonce_id", nullable = false)
    private AnnonceMeuble annonce;

    @Column(name = "acheteur_id", nullable = false)
    private UUID acheteurId;

    @Column(name = "acheteur_nom", nullable = false)
    private String acheteurNom;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal montant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MethodePaiement methode;

    @Column(name = "reference_transaction", nullable = false, unique = true, length = 60)
    private String referenceTransaction;

    @Column(name = "carte_masquee", length = 24)
    private String carteMasquee;

    @Column(name = "adresse_livraison", length = 250)
    private String adresseLivraison;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatutPaiement statut;

    @Column(name = "date_paiement", nullable = false)
    private LocalDateTime datePaiement;
}
