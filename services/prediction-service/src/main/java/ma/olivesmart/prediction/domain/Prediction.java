package ma.olivesmart.prediction.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Prediction de dose produite par une version de modele.
 *
 * <p>{@code empreinteEntree} rend la prediction reproductible et tracable : deux
 * requetes identiques produisent la meme empreinte.</p>
 */
@Entity
@Table(name = "prediction")
public class Prediction {

    @Id
    private UUID id;

    @Column(name = "parcel_id", nullable = false)
    private UUID parcelId;

    @Column(name = "modele_code", nullable = false, length = 64)
    private String modeleCode;

    @Column(name = "version", nullable = false, length = 32)
    private String version;

    @Column(name = "dose_mm", nullable = false)
    private double doseMm;

    @Column(name = "bas_mm", nullable = false)
    private double basMm;

    @Column(name = "haut_mm", nullable = false)
    private double hautMm;

    @Column(name = "strategie", nullable = false, length = 40)
    private String strategie;

    @Column(name = "borne_inferieure", nullable = false)
    private boolean borneInferieure;

    @Column(name = "empreinte_entree", nullable = false, length = 128)
    private String empreinteEntree;

    @Column(name = "produite_le", nullable = false)
    private Instant produiteLe;

    protected Prediction() {
    }

    public Prediction(UUID id, UUID parcelId, String modeleCode, String version, double doseMm,
                      double basMm, double hautMm, String strategie, boolean borneInferieure,
                      String empreinteEntree) {
        if (basMm > doseMm || hautMm < doseMm) {
            throw new IllegalArgumentException("L'intervalle doit encadrer la dose");
        }
        this.id = id;
        this.parcelId = parcelId;
        this.modeleCode = modeleCode;
        this.version = version;
        this.doseMm = doseMm;
        this.basMm = basMm;
        this.hautMm = hautMm;
        this.strategie = strategie;
        this.borneInferieure = borneInferieure;
        this.empreinteEntree = empreinteEntree;
        this.produiteLe = Instant.now();
    }

    /** Largeur totale de l'intervalle de prevision (mm). */
    public double largeurMm() {
        return hautMm - basMm;
    }

    public UUID getId() {
        return id;
    }

    public UUID getParcelId() {
        return parcelId;
    }

    public String getModeleCode() {
        return modeleCode;
    }

    public String getVersion() {
        return version;
    }

    public double getDoseMm() {
        return doseMm;
    }

    public double getBasMm() {
        return basMm;
    }

    public double getHautMm() {
        return hautMm;
    }

    public String getStrategie() {
        return strategie;
    }

    public boolean isBorneInferieure() {
        return borneInferieure;
    }

    public String getEmpreinteEntree() {
        return empreinteEntree;
    }

    public Instant getProduiteLe() {
        return produiteLe;
    }
}
