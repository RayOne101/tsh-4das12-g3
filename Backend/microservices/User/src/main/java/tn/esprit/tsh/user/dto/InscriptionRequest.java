package tn.esprit.tsh.user.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tn.esprit.tsh.user.entity.RoleType;

import java.util.Locale;

public record InscriptionRequest(
        @NotBlank @Size(min = 2, max = 100) String nom,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 20) String telephone,
        @NotBlank @Size(min = 6, max = 128) String password,
        @NotNull AccountType role
) {
    public InscriptionRequest {
        nom = nom == null ? null : nom.strip();
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        telephone = telephone == null || telephone.isBlank() ? null : telephone.strip();
    }

    public enum AccountType {
        STUDENT(RoleType.ROLE_USER),
        OWNER(RoleType.ROLE_PROPRIETAIRE),
        TRANSPORTER(RoleType.ROLE_TRANSPORTEUR);

        private final RoleType realmRole;

        AccountType(RoleType realmRole) {
            this.realmRole = realmRole;
        }

        public RoleType realmRole() {
            return realmRole;
        }

        @JsonCreator
        public static AccountType parse(String value) {
            return valueOf(value.toUpperCase(Locale.ROOT));
        }
    }
}
