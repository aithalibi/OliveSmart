package ma.olivesmart.prediction.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Calibration conforme sur fenetre glissante : le quantile des residus absolus
 * definit la demi-largeur de l'intervalle de prevision.
 *
 * <p>Reference : rapport de recherche, calibration 365 jours, couverture
 * observee 89,7 %, largeur moyenne 18,7 mm.</p>
 */
@Entity
@Table(name = "calibration")
public class CalibrationConforme {

    @Id
    private UUID id;

    @Column(name = "modele_code", nullable = false, length = 64)
    private String modeleCode;

    @Column(name = "version", nullable = false, length = 32)
    private String version;

    @Column(name = "strategie", nullable = false, length = 40)
    private String strategie;

    @Column(name = "niveau", nullable = false)
    private double niveau;

    @Column(name = "quantile_mm", nullable = false)
    private double quantileMm;

    @Column(name = "fenetre_debut", nullable = false)
    private LocalDate fenetreDebut;

    @Column(name = "fenetre_fin", nullable = false)
    private LocalDate fenetreFin;

    @Column(name = "nb_residus", nullable = false)
    private int nbResidus;

    @Column(name = "couverture_observee_pct")
    private Double couvertureObserveePct;

    protected CalibrationConforme() {
    }

    public CalibrationConforme(UUID id, String modeleCode, String version, String strategie,
                               double niveau, double quantileMm, LocalDate fenetreDebut,
                               LocalDate fenetreFin, int nbResidus, Double couvertureObserveePct) {
        if (niveau <= 0 || niveau >= 1) {
            throw new IllegalArgumentException("Le niveau de calibration doit etre dans ]0;1[");
        }
        this.id = id;
        this.modeleCode = modeleCode;
        this.version = version;
        this.strategie = strategie;
        this.niveau = niveau;
        this.quantileMm = quantileMm;
        this.fenetreDebut = fenetreDebut;
        this.fenetreFin = fenetreFin;
        this.nbResidus = nbResidus;
        this.couvertureObserveePct = couvertureObserveePct;
    }

    public UUID getId() {
        return id;
    }

    public String getModeleCode() {
        return modeleCode;
    }

    public String getVersion() {
        return version;
    }

    public String getStrategie() {
        return strategie;
    }

    public double getNiveau() {
        return niveau;
    }

    public double getQuantileMm() {
        return quantileMm;
    }

    public LocalDate getFenetreDebut() {
        return fenetreDebut;
    }

    public LocalDate getFenetreFin() {
        return fenetreFin;
    }

    public int getNbResidus() {
        return nbResidus;
    }

    public Double getCouvertureObserveePct() {
        return couvertureObserveePct;
    }
}
