package tn.esprit.tsh.colocation.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.tsh.colocation.entity.StatutAnnonce;

/** Corps de {@code PATCH /api/colocations/annonces/{id}/statut}. */
@Getter
@Setter
@NoArgsConstructor
public class StatutAnnonceRequestDTO {

    /** Nouveau statut : ACTIVE, SUSPENDUE ou CLOTUREE. */
    @NotNull(message = "Le statut est obligatoire")
    private StatutAnnonce statut;
}
