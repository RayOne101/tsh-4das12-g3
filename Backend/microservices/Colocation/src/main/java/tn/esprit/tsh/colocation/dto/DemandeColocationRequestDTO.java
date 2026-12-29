
package tn.esprit.tsh.colocation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * DTO de requête pour la création d'une demande de colocation.
 *
 * Ce DTO transporte les informations fournies par le client :
 * l'identifiant de l'annonce, l'identifiant du destinataire
 * et le message accompagnant la demande.
 *
 * L'id, le statut et le demandeurId sont gérés côté serveur.
 */
@Getter
@Setter
@NoArgsConstructor
public class DemandeColocationRequestDTO {

    /**
     * UUID de l'annonce concernée par la demande.
     */
    @NotNull(message = "L'identifiant de l'annonce est obligatoire")
    private UUID annonceId;

    /**
     * UUID de l'utilisateur destinataire de la demande.
     */
    @NotNull(message = "L'identifiant du destinataire est obligatoire")
    private UUID cibleId;

    /**
     * Message accompagnant la demande.
     */
    @NotBlank(message = "Le message de la demande est obligatoire")
    private String message;
}
