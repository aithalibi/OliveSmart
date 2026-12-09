package ma.olivesmart.monitoring.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/** Contrats d'entree et de sortie de l'API de supervision. */
public final class MonitoringDtos {

    private MonitoringDtos() {
    }

    public record HeartbeatRequest(
            @NotBlank(message = "serviceName obligatoire")
            @Size(max = 60, message = "serviceName limite a 60 caracteres")
            String serviceName,

            @NotBlank(message = "instanceId obligatoire")
            @Size(max = 120, message = "instanceId limite a 120 caracteres")
            String instanceId,

            @NotBlank(message = "status obligatoire")
            @Pattern(regexp = "UP|DEGRADED|DOWN", message = "status doit valoir UP, DEGRADED ou DOWN")
            String status,

            @NotNull(message = "latencyMs obligatoire")
            @Min(value = 0, message = "latencyMs doit etre positif")
            Integer latencyMs,

            @NotNull(message = "errorCount obligatoire")
            @Min(value = 0, message = "errorCount doit etre positif")
            Integer errorCount
    ) {
    }

    public record HeartbeatView(
            Long id,
            String serviceName,
            String instanceId,
            Instant reportedAt,
            String status,
            Integer latencyMs,
            Integer errorCount
    ) {
    }

    /**
     * @param up derniere preuve de vie recue dans la fenetre de fraicheur
     */
    public record ServiceHealth(
            String serviceName,
            String instanceId,
            Instant reportedAt,
            String status,
            Integer latencyMs,
            Integer errorCount,
            boolean up
    ) {
    }
}
