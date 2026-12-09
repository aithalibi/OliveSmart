package ma.olivesmart.alert.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import ma.olivesmart.common.domain.exception.DomainException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Alerte agronomique ou technique rattachee a une parcelle.
 *
 * <p>Une alerte nait OUVERTE et ne peut etre acquittee qu'une seule fois :
 * l'acquittement horodate la transition et memorise l'auteur, ce qui rend
 * l'historique verifiable cote applicatif.</p>
 */
@Entity
@Table(name = "alert")
public class Alert {

    @Id
    private UUID id;

    @Column(name = "parcel_id", nullable = false)
    private UUID parcelId;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private Severity severity;

    @Column(nullable = false, length = 60)
    private String code;

    @Column(nullable = false, length = 500)
    private String message;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private AlertStatus status;

    @Column(name = "raised_at", nullable = false)
    private Instant raisedAt;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    @Column(name = "acknowledged_by")
    private UUID acknowledgedBy;

    protected Alert() {
        // requis par JPA
    }

    public Alert(UUID id, UUID parcelId, Severity severity, String code, String message) {
        if (id == null) {
            throw new DomainException("ALERT_ID_REQUIRED", "L'identifiant de l'alerte est obligatoire");
        }
        if (parcelId == null) {
            throw new DomainException("ALERT_PARCEL_REQUIRED", "La parcelle de l'alerte est obligatoire");
        }
        if (severity == null) {
            throw new DomainException("ALERT_SEVERITY_INVALID", "La gravite de l'alerte est obligatoire");
        }
        validateCode(code);
        if (message == null || message.isBlank()) {
            throw new DomainException("ALERT_MESSAGE_REQUIRED", "Le message de l'alerte est obligatoire");
        }
        this.id = id;
        this.parcelId = parcelId;
        this.severity = severity;
        this.code = code.trim();
        this.message = message.trim();
        this.status = AlertStatus.OPEN;
        this.raisedAt = Instant.now();
    }

    /** Acquitte l'alerte ; une seconde acquisition est refusee. */
    public void acknowledge(UUID actorId) {
        if (actorId == null) {
            throw new DomainException("ALERT_ACTOR_REQUIRED", "L'auteur de l'acquittement est obligatoire");
        }
        if (status == AlertStatus.ACKNOWLEDGED) {
            throw new DomainException("ALERT_ALREADY_ACKNOWLEDGED", "Alerte deja acquittee : " + id);
        }
        this.status = AlertStatus.ACKNOWLEDGED;
        this.acknowledgedAt = Instant.now();
        this.acknowledgedBy = actorId;
    }

    /**
     * Verifie qu'un code d'alerte respecte le format attendu : majuscules,
     * chiffres et soulignes, 60 caracteres au plus (contrainte de colonne).
     */
    public static void validateCode(String code) {
        if (code == null || code.isBlank()) {
            throw new DomainException("ALERT_CODE_REQUIRED", "Le code de l'alerte est obligatoire");
        }
        String trimmed = code.trim();
        if (trimmed.length() > 60) {
            throw new DomainException("ALERT_CODE_INVALID", "Le code ne doit pas depasser 60 caracteres");
        }
        if (!trimmed.matches("[A-Z0-9_]+")) {
            throw new DomainException("ALERT_CODE_INVALID",
                    "Le code doit etre compose de majuscules, chiffres et soulignes");
        }
    }

    /**
     * Verifie qu'une gravite fait partie des valeurs autorisees.
     */
    public static Severity requireSeverity(Severity severity) {
        if (severity == null) {
            throw new DomainException("ALERT_SEVERITY_INVALID", "La gravite de l'alerte est obligatoire");
        }
        return severity;
    }

    public boolean isOpen() {
        return status == AlertStatus.OPEN;
    }

    public UUID getId() {
        return id;
    }

    public UUID getParcelId() {
        return parcelId;
    }

    public Severity getSeverity() {
        return severity;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public AlertStatus getStatus() {
        return status;
    }

    public Instant getRaisedAt() {
        return raisedAt;
    }

    public Instant getAcknowledgedAt() {
        return acknowledgedAt;
    }

    public UUID getAcknowledgedBy() {
        return acknowledgedBy;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof Alert alert && Objects.equals(id, alert.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
