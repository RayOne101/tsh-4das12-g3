package tn.esprit.tsh.colocation.exception;

import org.springframework.http.HttpStatus;

/**
 * Exception levée lors de la violation d'une règle métier.
 *
 * <p>Exemples : demande de colocation à soi-même, demande en double,
 * transition de statut invalide, annonce non {@code ACTIVE}, ou utilisateur
 * non autorisé à répondre à une demande.</p>
 *
 * <p>Contrairement à {@link ResourceNotFoundException} (404 fixe), cette
 * exception transporte un {@link HttpStatus} afin de renvoyer le code HTTP
 * adapté (400, 403 ou 409), intercepté ensuite par le
 * {@code GlobalExceptionHandler}.</p>
 *
 * <p>Elle étend {@link RuntimeException} (unchecked) pour ne pas alourdir les
 * signatures de méthodes.</p>
 */
public class BusinessRuleException extends RuntimeException {

    /** Code HTTP associé à la violation (400, 403 ou 409). */
    private final HttpStatus status;

    /**
     * Construit l'exception avec un statut HTTP par défaut {@code 400}.
     *
     * @param message le message explicatif de la règle violée
     */
    public BusinessRuleException(String message) {
        this(message, HttpStatus.BAD_REQUEST);
    }

    /**
     * Construit l'exception avec un message et un statut HTTP explicite.
     *
     * @param message le message explicatif de la règle violée
     * @param status  le code HTTP à renvoyer (ex. {@code HttpStatus.CONFLICT})
     */
    public BusinessRuleException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    /**
     * Retourne le statut HTTP associé à cette violation.
     *
     * @return le {@link HttpStatus} à utiliser dans la réponse d'erreur
     */
    public HttpStatus getStatus() {
        return status;
    }
}