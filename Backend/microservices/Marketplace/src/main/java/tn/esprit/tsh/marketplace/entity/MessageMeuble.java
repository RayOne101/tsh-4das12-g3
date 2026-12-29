package tn.esprit.tsh.marketplace.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "messages_meuble")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MessageMeuble {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annonce_id", nullable = false)
    private AnnonceMeuble annonce;

    @Column(name = "expediteur_id", nullable = false)
    private UUID expediteurId;

    @Column(name = "expediteur_nom", nullable = false)
    private String expediteurNom;

    @Column(name = "destinataire_id", nullable = false)
    private UUID destinataireId;

    @Column(name = "destinataire_nom", nullable = false)
    private String destinataireNom;

    @Column(nullable = false, length = 1000)
    private String contenu;

    @Column(name = "date_envoi", nullable = false)
    private LocalDateTime dateEnvoi;
}
