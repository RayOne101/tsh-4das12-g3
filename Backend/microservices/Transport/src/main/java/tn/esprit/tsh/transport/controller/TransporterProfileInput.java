package tn.esprit.tsh.transport.controller;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

record TransporterProfileInput(
        @NotBlank(message = "Indique le nom complet.") @Size(max = 100, message = "100 caractères maximum.") String name,
        @NotBlank(message = "Indique le numéro de téléphone.")
        @Pattern(regexp = "[+]216[0-9]{8}", message = "Saisis +216 suivi de 8 chiffres.") String phone,
        @NotBlank(message = "Indique la ville.") @Size(max = 80, message = "80 caractères maximum.") String city,
        @NotBlank(message = "Indique les zones desservies.") @Size(max = 200, message = "200 caractères maximum.") String zones,
        @NotBlank(message = "Indique le véhicule.") @Size(max = 80, message = "80 caractères maximum.") String vehicle,
        @NotNull(message = "Indique le volume.")
        @DecimalMin(value = "0.01", message = "Le volume doit être positif.")
        @Digits(integer = 4, fraction = 2, message = "4 chiffres et 2 décimales maximum.") BigDecimal capacity,
        @NotNull(message = "Indique le tarif.")
        @DecimalMin(value = "0.001", message = "Le tarif doit être positif.")
        @Digits(integer = 6, fraction = 3, message = "6 chiffres et 3 décimales maximum.") BigDecimal baseRate,
        @NotBlank(message = "Indique tes disponibilités.") @Size(max = 120, message = "120 caractères maximum.") String availability,
        @NotNull(message = "Indique si l’aide est incluse.") Boolean helperIncluded,
        @Size(max = 500, message = "500 caractères maximum.") String description
) {
    TransporterProfileInput {
        name = emptyIfBlank(name);
        city = emptyIfBlank(city);
        zones = emptyIfBlank(zones);
        vehicle = emptyIfBlank(vehicle);
        availability = emptyIfBlank(availability);
    }

    private static String emptyIfBlank(String value) {
        return value != null && TransportText.isBlank(value) ? "" : value;
    }
}
