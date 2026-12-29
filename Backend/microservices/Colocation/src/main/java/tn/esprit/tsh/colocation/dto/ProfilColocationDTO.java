package tn.esprit.tsh.colocation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.tsh.colocation.entity.Ambiance;
import tn.esprit.tsh.colocation.entity.RythmeVie;

import java.math.BigDecimal;

/**
 * Critères de colocation de l'utilisateur connecté (requête et réponse).
 *
 * <p>Chaque utilisateur ne lit et ne modifie que son propre profil ;
 * l'identifiant vient du JWT et n'apparaît donc pas ici.</p>
 */
@Getter
@Setter
@NoArgsConstructor
public class ProfilColocationDTO {

    @NotBlank(message = "La ville est obligatoire")
    @Size(max = 100, message = "La ville ne doit pas depasser 100 caracteres")
    private String ville;

    @NotNull(message = "Le budget maximal est obligatoire")
    @Positive(message = "Le budget maximal doit etre strictement positif")
    private BigDecimal budgetMax;

    @Size(max = 150, message = "L'etablissement ne doit pas depasser 150 caracteres")
    private String etablissement;

    private Boolean fumeur;

    private Boolean animauxAcceptes;

    private RythmeVie rythmeVie;

    private Ambiance ambiance;
}
