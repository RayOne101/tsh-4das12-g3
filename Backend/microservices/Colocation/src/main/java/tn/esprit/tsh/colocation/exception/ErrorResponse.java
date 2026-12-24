package tn.esprit.tsh.colocation.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.http.HttpStatus;

import java.time.LocalDateTime;

/**
 * Corps JSON standard des réponses d'erreur de l'API Colocation.
 *
 * <p>Produit par le {@code GlobalExceptionHandler} et renvoyé au client sous
 * une forme homogène pour toutes les erreurs (404, 400, 403, 409, 500...).</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ErrorResponse {

    /** Date et heure auxquelles l'erreur s'est produite. */
    private LocalDateTime timestamp;

    /** Code HTTP numérique (ex. 404, 400, 403, 409, 500). */
    private int status;

    /** Libellé HTTP (ex. "Not Found", "Bad Request"). */
    private String error;

    /** Description détaillée de l'erreur. */
    private String message;

    /** Endpoint concerné (chemin de la requête). */
    private String path;

    /** Même texte que {@code message}, sous le nom attendu par le front-end commun (format ProblemDetail). */
    public String getDetail() {
        return message;
    }

    /**
     * Fabrique une réponse d'erreur à partir d'un statut HTTP, d'un message et
     * du chemin de la requête.
     *
     * @param status  le statut HTTP (fournit code + libellé)
     * @param message la description de l'erreur
     * @param path    le chemin de l'endpoint
     * @return une {@link ErrorResponse} prête à être renvoyée
     */
    public static ErrorResponse of(HttpStatus status, String message, String path) {
        return new ErrorResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                path
        );
    }
}