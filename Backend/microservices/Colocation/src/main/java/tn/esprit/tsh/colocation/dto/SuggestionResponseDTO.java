package tn.esprit.tsh.colocation.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.List;

/**
 * Suggestion renvoyée au client : l'annonce et sa compatibilité.
 *
 * <p>COL-06 : le profil de l'annonceur (budget, établissement, préférences)
 * n'est jamais renvoyé, seulement le nom des critères compatibles.</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SuggestionResponseDTO {

    private AnnonceResponseDTO annonce;

    /** Score de compatibilité, de 0 à 100. */
    private int score;

    /** Critères compatibles : BUDGET, VILLE, ETABLISSEMENT, PREFERENCES. */
    private List<String> criteresCompatibles;

    private Instant dateCalcul;
}
