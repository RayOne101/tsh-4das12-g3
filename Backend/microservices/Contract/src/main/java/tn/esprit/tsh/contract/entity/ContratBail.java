package tn.esprit.tsh.contract.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "contrats_bail")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ContratBail {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID logementId;

    @Column(nullable = false)
    private UUID locataireId;

    @Column(nullable = false)
    private UUID proprietaireId;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal loyerMensuel;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal depotGarantie;

    @Column(nullable = false)
    private LocalDate dateDebut;

    @Column(nullable = false)
    private LocalDate dateFin;

    @Column(length = 512)
    private String urlPdfMinio;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutContrat statut;

    @Column(nullable = false, updatable = false)
    private Instant dateCreation;

    @PrePersist
    void onCreate() {
        if (statut == null) {
            statut = StatutContrat.BROUILLON;
        }
        if (dateCreation == null) {
            dateCreation = Instant.now();
        }
    }
}
