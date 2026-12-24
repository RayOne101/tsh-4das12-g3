package tn.esprit.tsh.colocation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.tsh.colocation.entity.TypeAnnonce;

import java.math.BigDecimal;

/**
 * DTO de requête pour la création d'une annonce de colocation.
 *
 * <p>Ce DTO transporte uniquement les données que le client est autorisé à
 * fournir lors d'un <code>POST</code>. Il ne contient volontairement ni
 * {@code id} (généré par la base), ni {@code statut} (fixé à
 * {@code ACTIVE} côté serveur), ni {@code utilisateurId} (extrait du JWT).</p>
 */
@Getter
@Setter
@NoArgsConstructor
public class AnnonceRequestDTO {

    /** Titre de l'annonce : obligatoire, non vide, longueur maximale 150. */
    @NotBlank
    @Size(max = 150)
    private String titre;

    /** Ville du logement : obligatoire, non vide, longueur maximale 100. */
    @NotBlank
    @Size(max = 100)
    private String ville;

    /**
     * Loyer de l'annonce : obligatoire et strictement positif.
     * {@link BigDecimal} garantit la précision des montants (devise TND).
     */
    @NotNull
    @Positive
    private BigDecimal loyer;

    /** Indique si le logement est meublé : facultatif (défaut false). */
    private Boolean meuble;

    /** Type de l'annonce (propose ou cherche un logement) : obligatoire. */
    @NotNull
    private TypeAnnonce typeAnnonce;
}