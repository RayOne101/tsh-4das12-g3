package tn.esprit.tsh.colocation.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

/**
 * Gestionnaire global des exceptions du microservice Colocation.
 *
 * <p>Intercepte les exceptions levées par les contrôleurs et renvoie une
 * réponse JSON homogène ({@link ErrorResponse}) avec le bon code HTTP.</p>
 *
 * <table>
 *   <caption>Mapping exception → HTTP</caption>
 *   <tr><th>Exception</th><th>HTTP</th></tr>
 *   <tr><td>ResourceNotFoundException</td><td>404</td></tr>
 *   <tr><td>BusinessRuleException</td><td>getStatus() (400/403/409)</td></tr>
 *   <tr><td>MethodArgumentNotValidException</td><td>400</td></tr>
 *   <tr><td>JSON illisible ou identifiant mal formé</td><td>400</td></tr>
 *   <tr><td>Route inconnue / méthode non supportée</td><td>404 / 405</td></tr>
 *   <tr><td>Exception (générique)</td><td>500</td></tr>
 * </table>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Traite les ressources introuvables → HTTP 404.
     *
     * @param ex    l'exception levée
     * @param request la requête HTTP courante (pour le champ {@code path})
     * @return une {@link ResponseEntity} contenant l'`ErrorResponse` (404)
     */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleResourceNotFound(
            ResourceNotFoundException ex, HttpServletRequest request) {
        ErrorResponse body = ErrorResponse.of(
                HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    /**
     * Traite les violations de règle métier → statut fourni par l'exception.
     *
     * @param ex    l'exception levée
     * @param request la requête HTTP courante
     * @return une {@link ResponseEntity} avec le statut de `ex.getStatus()`
     */
    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ErrorResponse> handleBusinessRule(
            BusinessRuleException ex, HttpServletRequest request) {
        ErrorResponse body = ErrorResponse.of(
                ex.getStatus(), ex.getMessage(), request.getRequestURI());
        return ResponseEntity.status(ex.getStatus()).body(body);
    }

    /**
     * Traite les erreurs de validation des DTO → HTTP 400.
     * Concatène les messages des champs en erreur.
     *
     * @param ex    l'exception levée par {@code @Valid}
     * @param request la requête HTTP courante
     * @return une {@link ResponseEntity} contenant l'`ErrorResponse` (400)
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining(", "));
        ErrorResponse body = ErrorResponse.of(
                HttpStatus.BAD_REQUEST, message, request.getRequestURI());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /** Traite un JSON illisible, une valeur d'enum inconnue ou un UUID mal formé → HTTP 400. */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorResponse> handleRequeteIllisible(Exception ex, HttpServletRequest request) {
        return ResponseEntity.badRequest().body(ErrorResponse.of(
                HttpStatus.BAD_REQUEST, "Requete invalide : format ou valeur incorrecte", request.getRequestURI()));
    }

    /** Traite une route inconnue → HTTP 404. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleRouteInconnue(
            NoResourceFoundException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ErrorResponse.of(
                HttpStatus.NOT_FOUND, "Route introuvable", request.getRequestURI()));
    }

    /** Traite une méthode HTTP non supportée → HTTP 405. */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodeNonSupportee(
            HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(ErrorResponse.of(
                HttpStatus.METHOD_NOT_ALLOWED, ex.getMessage(), request.getRequestURI()));
    }

    /**
     * Traite toute exception non gérée → HTTP 500.
     *
     * @param ex    l'exception levée
     * @param request la requête HTTP courante
     * @return une {@link ResponseEntity} contenant l'`ErrorResponse` (500)
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneric(
            Exception ex, HttpServletRequest request) {
        // Le détail va dans les logs : il peut contenir des informations internes (SQL, classes...).
        log.error("Erreur non geree sur {}", request.getRequestURI(), ex);
        ErrorResponse body = ErrorResponse.of(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Erreur interne du serveur",
                request.getRequestURI());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }
}