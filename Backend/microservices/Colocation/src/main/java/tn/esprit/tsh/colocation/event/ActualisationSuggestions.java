package tn.esprit.tsh.colocation.event;

import org.springframework.stereotype.Component;
import tn.esprit.tsh.colocation.service.ISuggestionService;

/** Décide quelles suggestions recalculer après un événement (COL-05). */
@Component
public class ActualisationSuggestions {

    private final ISuggestionService suggestionService;

    public ActualisationSuggestions(ISuggestionService suggestionService) {
        this.suggestionService = suggestionService;
    }

    public void traiter(EvenementColocation evenement) {
        switch (evenement.type()) {
            // Une annonce ou un profil peut changer les suggestions de tout le monde.
            case ANNONCE_PUBLIEE, ANNONCE_MODIFIEE, ANNONCE_SUPPRIMEE, ANNONCE_STATUT_CHANGE, PROFIL_MODIFIE ->
                    suggestionService.actualiserTous();
            // Une demande ne concerne que ses deux parties.
            case DEMANDE_RECUE, DEMANDE_STATUT_CHANGE -> {
                suggestionService.actualiserPour(evenement.acteurId());
                suggestionService.actualiserPour(evenement.destinataireId());
            }
        }
    }
}
