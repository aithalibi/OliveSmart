package ma.olivesmart.prediction.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Version entrainee d'un modele, avec ses metriques de validation.
 *
 * <p>{@code mlflowRunId} relie la version a l'experience d'entrainement ; les
 * deux graines rendent l'experience reproductible (rapport de recherche).</p>
 */
@Entity
@Table(name = "version_modele")
public class VersionModele {

    @Id
    private UUID id;

    @Column(name = "modele_id", nullable = false)
    private UUID modeleId;

    @Column(name = "version", nullable = false, length = 32)
    private String version;

    @Column(name = "mlflow_run_id", length = 64)
    private String mlflowRunId;

    @Column(name = "graine_simulation")
    private Integer graineSimulation;

    @Column(name = "graine_entrainement")
    private Integer graineEntrainement;

    @Column(name = "rmse_saisonniere_mm")
    private Double rmseSaisonniereMm;

    @Column(name = "couverture_saison_pct")
    private Double couvertureSaisonPct;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 16)
    private StatutVersion statut;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "publie_le")
    private Instant publieLe;

    protected VersionModele() {
    }

    public VersionModele(UUID id, UUID modeleId, String version, String mlflowRunId,
                         Integer graineSimulation, Integer graineEntrainement,
                         Double rmseSaisonniereMm, Double couvertureSaisonPct) {
        this.id = id;
        this.modeleId = modeleId;
        this.version = version;
        this.mlflowRunId = mlflowRunId;
        this.graineSimulation = graineSimulation;
        this.graineEntrainement = graineEntrainement;
        this.rmseSaisonniereMm = rmseSaisonniereMm;
        this.couvertureSaisonPct = couvertureSaisonPct;
        this.statut = StatutVersion.CANDIDATE;
        this.creeLe = Instant.now();
    }

    /**
     * Promeut la version en production.
     *
     * @param at instant de promotion
     */
    public void promouvoir(Instant at) {
        if (statut == StatutVersion.ARCHIVEE) {
            throw new IllegalStateException("Une version archivee ne peut pas etre promue");
        }
        this.statut = StatutVersion.PROMUE;
        this.publieLe = at;
    }

    /**
     * Archive la version, la rendant indisponible pour le service.
     *
     * @param at instant d'archivage
     */
    public void archiver(Instant at) {
        this.statut = StatutVersion.ARCHIVEE;
        this.retireLe = at;
    }

    /** Met a jour les metriques apres une recalibration. */
    public void rafraichirMetriques(Double rmseMm, Double couverturePct) {
        this.rmseSaisonniereMm = rmseMm;
        this.couvertureSaisonPct = couverturePct;
    }

    @Column(name = "retire_le")
    private Instant retireLe;

    public UUID getId() {
        return id;
    }

    public UUID getModeleId() {
        return modeleId;
    }

    public String getVersion() {
        return version;
    }

    public String getMlflowRunId() {
        return mlflowRunId;
    }

    public Integer getGraineSimulation() {
        return graineSimulation;
    }

    public Integer getGraineEntrainement() {
        return graineEntrainement;
    }

    public Double getRmseSaisonniereMm() {
        return rmseSaisonniereMm;
    }

    public Double getCouvertureSaisonPct() {
        return couvertureSaisonPct;
    }

    public StatutVersion getStatut() {
        return statut;
    }

    public Instant getCreeLe() {
        return creeLe;
    }

    public Instant getPublieLe() {
        return publieLe;
    }

    public Instant getRetireLe() {
        return retireLe;
    }
}
