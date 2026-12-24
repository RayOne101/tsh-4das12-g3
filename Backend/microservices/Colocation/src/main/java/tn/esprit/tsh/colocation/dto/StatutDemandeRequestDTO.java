package tn.esprit.tsh.colocation.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.tsh.colocation.entity.StatutDemande;

/** Corps de {@code PATCH /api/colocations/demandes/{id}/statut}. */
@Getter
@Setter
@NoArgsConstructor
public class StatutDemandeRequestDTO {

    /** Nouveau statut : ACCEPTEE, REFUSEE ou ANNULEE. */
    @NotNull(message = "Le statut est obligatoire")
    private StatutDemande statut;
}
