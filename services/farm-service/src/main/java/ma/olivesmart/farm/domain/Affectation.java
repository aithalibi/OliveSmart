package ma.olivesmart.farm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import ma.olivesmart.common.domain.exception.DomainException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Affectation d'un agronome a une parcelle, sur une periode donnee.
 *
 * <p>Sans affectation en cours, une recommandation ne trouve pas de valideur :
 * la regle {@code VALIDATION_HUMAINE} reste bloquante.</p>
 */
@Entity
@Table(name = "assignment")
public class Affectation {

    @Id
    private UUID id;

    @Column(name = "parcel_id", nullable = false)
    private UUID parcelId;

    @Column(name = "agronomist_id", nullable = false)
    private UUID agronomeId;

    @Column(name = "starts_on", nullable = false)
    private LocalDate debut;

    @Column(name = "ends_on")
    private LocalDate fin;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Affectation() {
        // requis par JPA
    }

    public Affectation(UUID id, UUID parcelId, UUID agronomeId, LocalDate debut, LocalDate fin) {
        if (parcelId == null) {
            throw new DomainException("ASSIGNMENT_PARCEL_REQUIRED", "La parcelle est obligatoire");
        }
        if (agronomeId == null) {
            throw new DomainException("ASSIGNMENT_AGRONOMIST_REQUIRED", "L'agronome est obligatoire");
        }
        if (debut == null) {
            throw new DomainException("ASSIGNMENT_START_REQUIRED", "La date de debut est obligatoire");
        }
        if (fin != null && fin.isBefore(debut)) {
            throw new DomainException("ASSIGNMENT_RANGE_INVALID", "La fin ne peut pas preceder le debut");
        }
        this.id = id;
        this.parcelId = parcelId;
        this.agronomeId = agronomeId;
        this.debut = debut;
        this.fin = fin;
        this.createdAt = Instant.now();
    }

    /** Vrai si l'affectation couvre le jour donne. */
    public boolean covers(LocalDate day) {
        return !day.isBefore(debut) && (fin == null || !day.isAfter(fin));
    }

    /** Cloture l'affectation a la date donnee ; sans effet si deja close. */
    public void close(LocalDate day) {
        if (fin == null) {
            this.fin = day;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getParcelId() {
        return parcelId;
    }

    public UUID getAgronomeId() {
        return agronomeId;
    }

    public LocalDate getDebut() {
        return debut;
    }

    public LocalDate getFin() {
        return fin;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
