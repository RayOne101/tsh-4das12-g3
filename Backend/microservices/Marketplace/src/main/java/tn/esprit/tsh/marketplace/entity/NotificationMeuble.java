package tn.esprit.tsh.marketplace.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "notifications_meuble")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationMeuble {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "destinataire_id", nullable = false)
    private UUID destinataireId;

    @Column(name = "acteur_id", nullable = false)
    private UUID acteurId;

    @Column(name = "acteur_nom", nullable = false)
    private String acteurNom;

    @Column(name = "annonce_id")
    private UUID annonceId;

    @Column(name = "annonce_titre", length = 150)
    private String annonceTitre;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private TypeNotificationMeuble type;

    @Column(nullable = false, length = 150)
    private String titre;

    @Column(nullable = false, length = 500)
    private String message;

    @Column(nullable = false)
    @Builder.Default
    private boolean lue = false;

    @Column(name = "date_creation", nullable = false)
    private LocalDateTime dateCreation;
}
