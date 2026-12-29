package tn.esprit.tsh.colocation.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import tn.esprit.tsh.colocation.entity.StatutAnnonce;
import tn.esprit.tsh.colocation.entity.TypeAnnonce;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * DTO de réponse pour la consultation d'une annonce de colocation.
 *
 * <p>Ce DTO représente les données renvoyées au client. Contrairement au
 * {@link AnnonceRequestDTO}, il inclut l'{@code id} généré, le {@code statut}
 * géré côté serveur et l'{@code utilisateurId} du propriétaire.</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AnnonceResponseDTO {

    /** Identifiant unique de l'annonce (généré par le serveur). */
    private UUID id;

    /** Titre de l'annonce. */
    private String titre;

    /** Ville du logement. */
    private String ville;

    /** Loyer de l'annonce (précision monétaire via BigDecimal). */
    private BigDecimal loyer;

    /** Statut de l'annonce (géré côté serveur). */
    private StatutAnnonce statut;

    /** Indique si le logement est meublé. */
    private Boolean meuble;

    /** Type de l'annonce (propose ou cherche un logement). */
    private TypeAnnonce typeAnnonce;

    /** UUID du propriétaire de l'annonce (référence simple, sans relation JPA). */
    private UUID utilisateurId;
}