package tn.esprit.tsh.transport.controller;

import static tn.esprit.tsh.transport.controller.TransportText.stripWhitespace;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/transports")
class TransporterProfileController {

    private final TransporterProfiles profiles;

    TransporterProfileController(TransporterProfiles profiles) {
        this.profiles = profiles;
    }

    @GetMapping("/profils")
    @SecurityRequirements
    List<TransporterProfiles.Profile> search(
            @RequestParam(defaultValue = "") String city,
            @RequestParam(defaultValue = "") String vehicle,
            @RequestParam(defaultValue = "false") boolean helperIncluded,
            @RequestParam(defaultValue = "0") BigDecimal maxRate,
            @RequestParam(defaultValue = "0") BigDecimal minCapacity) {
        return profiles.search(stripWhitespace(city), stripWhitespace(vehicle), helperIncluded,
                maxRate.signum() > 0 ? maxRate : BigDecimal.ZERO,
                minCapacity.signum() > 0 ? minCapacity : BigDecimal.ZERO);
    }

    @GetMapping("/profils/{id}")
    @SecurityRequirements
    TransporterProfiles.Profile read(@PathVariable UUID id) {
        return profiles.findActive(id).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Ce profil transporteur est indisponible."));
    }

    @GetMapping("/mon-profil")
    ResponseEntity<TransporterProfiles.Profile> own(@AuthenticationPrincipal Jwt jwt) {
        return profiles.findByOwner(jwt.getSubject())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/profils")
    ResponseEntity<TransporterProfiles.Profile> create(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody TransporterProfileInput input) {
        var profile = profiles.create(jwt.getSubject(), input);
        return ResponseEntity.created(URI.create("/api/transports/profils/" + profile.id())).body(profile);
    }

    @PutMapping("/mon-profil")
    TransporterProfiles.Profile update(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody TransporterProfileInput input) {
        return profiles.update(jwt.getSubject(), input).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Tu n’as pas encore de profil transporteur."));
    }

    @DeleteMapping("/mon-profil")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deactivate(@AuthenticationPrincipal Jwt jwt) {
        profiles.deactivate(jwt.getSubject());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validationErrors(MethodArgumentNotValidException exception) {
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors()
                .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "Corrige les champs indiqués.");
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail malformedInput() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Vérifie le format des champs.");
    }

    @ExceptionHandler(DuplicateKeyException.class)
    ProblemDetail duplicateProfile() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Tu as déjà un profil transporteur.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail invalidData() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Les données du profil sont invalides.");
    }
}
