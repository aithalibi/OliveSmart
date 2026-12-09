package ma.olivesmart.alert.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.olivesmart.alert.domain.Alert;
import ma.olivesmart.alert.domain.Severity;

import java.time.Instant;
import java.util.UUID;

/** Contrats d'entree et de sortie de l'API des alertes. */
public final class AlertDtos {

    private AlertDtos() {
    }

    public record RaiseAlertRequest(
            @NotNull(message = "parcelle obligatoire")
            UUID parcelId,

            @NotNull(message = "gravite obligatoire")
            Severity severity,

            @NotBlank(message = "code obligatoire")
            @Size(max = 60, message = "le code ne doit pas depasser 60 caracteres")
            String code,

            @NotBlank(message = "message obligatoire")
            @Size(max = 500, message = "le message ne doit pas depasser 500 caracteres")
            String message
    ) {
    }

    public record AlertView(
            UUID id,
            UUID parcelId,
            String severity,
            String code,
            String message,
            String status,
            Instant raisedAt,
            Instant acknowledgedAt,
            UUID acknowledgedBy
    ) {

        public static AlertView of(Alert alert) {
            return new AlertView(
                    alert.getId(),
                    alert.getParcelId(),
                    alert.getSeverity().name(),
                    alert.getCode(),
                    alert.getMessage(),
                    alert.getStatus().name(),
                    alert.getRaisedAt(),
                    alert.getAcknowledgedAt(),
                    alert.getAcknowledgedBy());
        }
    }
}
