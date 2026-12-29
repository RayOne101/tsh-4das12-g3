package tn.esprit.tsh.colocation.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import tn.esprit.tsh.colocation.entity.StatutDemande;

import java.util.UUID;

/**
 * DTO de réponse pour la consultation d'une demande de colocation.
 *
 * <p>Ce DTO représente les données renvoyées au client. Contrairement au
 * {@link DemandeColocationRequestDTO}, il inclut l'{@code id} généré, le
 * {@code statut} géré côté serveur et l'{@code demandeurId} (émetteur).</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DemandeColocationResponseDTO {

    /** Identifiant unique de la demande (généré par le serveur). */
    private UUID id;

    /** Statut de la demande (géré côté serveur). */
    private StatutDemande statut;

    /** UUID de l'émetteur de la demande (extrait du JWT). */
    private UUID demandeurId;

    /** Nom du demandeur, ou null s'il n'est pas connu. */
    private String demandeurNom;

    /** UUID du destinataire de la demande. */
    private UUID cibleId;

    /** UUID de l'annonce concernée par la demande. */
    private UUID annonceId;

    /** Message libre accompagnant la demande. */
    private String message;
}