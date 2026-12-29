package tn.esprit.tsh.colocation.exception;

/**
 * Exception levée lorsqu'une ressource demandée est introuvable.
 *
 * <p>Utilisée par la couche Service lorsqu'un {@code findById} ne retourne
 * aucune entité (annonce ou demande de colocation). Elle sera interceptée par
 * le {@code GlobalExceptionHandler} pour produire une réponse HTTP 404.</p>
 *
 * <p>Elle étend {@link RuntimeException} (exception non vérifiée) afin de ne
 * pas alourdir les signatures de méthodes avec des {@code throws}.</p>
 */
public class ResourceNotFoundException extends RuntimeException {

    /**
     * Construit l'exception avec un message décrivant la ressource manquante.
     *
     * @param message le message explicatif (ex. "Annonce introuvable avec l'id ...")
     */
    public ResourceNotFoundException(String message) {
        super(message);
    }
}