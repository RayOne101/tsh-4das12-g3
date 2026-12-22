package tn.esprit.tsh.contract.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "paiements")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Paiement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID contratId;

    @Column(nullable = false)
    private UUID payeurId;

    @Column(nullable = false)
    private UUID destinataireId;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal montant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TypePaiement typePaiement;

    @Column(unique = true, length = 120)
    private String referenceTransaction;

    // Les lignes antérieures utilisent le webhook partagé (mode null).
    @Column(length = 24)
    private String modePaiement;

    @Column(unique = true)
    private String referencePrestataire;

    @Column(length = 4096)
    private String urlPaiement;

    @Column(precision = 12, scale = 2)
    private BigDecimal montantStripeEur;

    @Column(nullable = false)
    private LocalDateTime datePaiement;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutPaiement statut;

    @PrePersist
    void onCreate() {
        if (statut == null) {
            statut = StatutPaiement.EN_ATTENTE;
        }
        if (datePaiement == null) {
            datePaiement = LocalDateTime.now();
        }
    }
}
