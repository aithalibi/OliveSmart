package ma.olivesmart.auth.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import ma.olivesmart.auth.domain.Role;

import java.util.Set;
import java.util.UUID;

/** Contrats d'entree et de sortie de l'API d'authentification. */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @Email(message = "adresse email invalide")
            @NotBlank(message = "email obligatoire")
            String email,

            @NotBlank(message = "mot de passe obligatoire")
            @Size(min = 10, max = 128, message = "le mot de passe doit contenir entre 10 et 128 caracteres")
            String password,

            @NotBlank(message = "nom complet obligatoire")
            @Size(max = 120)
            String fullName,

            @Deprecated(forRemoval = true)
            @Size(max = 10, message = "trop de roles demandes")
            Set<Role> roles
    ) {
    }

    public record LoginRequest(
            @Email @NotBlank String email,
            @NotBlank String password
    ) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record ChangeRolesRequest(@NotEmpty Set<Role> roles) {
    }

    public record UserView(UUID id, String email, String fullName, Set<Role> roles, boolean enabled) {
    }

    public record TokenResponse(
            String accessToken,
            String refreshToken,
            String tokenType,
            long expiresInSeconds,
            UserView user
    ) {
    }
}
