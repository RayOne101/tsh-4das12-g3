package tn.esprit.tsh.contract.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "recus_paiement")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecuPaiement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true)
    private UUID paiementId;

    @Column(nullable = false, unique = true, length = 60)
    private String numeroRecu;

    @Column(nullable = false, length = 512)
    private String urlPdfMinio;

    @Column(nullable = false)
    private LocalDate dateGeneration;

    @PrePersist
    void onCreate() {
        if (dateGeneration == null) {
            dateGeneration = LocalDate.now();
        }
    }
}
