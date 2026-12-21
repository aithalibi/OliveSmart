package ma.olivesmart.analytics.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Alerte de qualite levee par le service analytics.
 *
 * <p>Une alerte ouverte bloque implicitement la promotion d'une nouvelle version
 * et declenche une demande de recalibration aupres du service de prediction.</p>
 */
@Entity
@Table(name = "alerte_qualite")
public class AlerteQualite {

    @Id
    private UUID id;

    @Column(name = "modele_code", nullable = false, length = 64)
    private String modeleCode;

    @Column(name = "modele_version", length = 32)
    private String modeleVersion;

    @Column(name = "metrique", nullable = false, length = 32)
    private String metrique;

    @Column(name = "valeur", nullable = false)
    private double valeur;

    @Column(name = "seuil", nullable = false)
    private double seuil;

    @Column(name = "message", nullable = false, length = 500)
    private String message;

    @Column(name = "elevee_le", nullable = false)
    private Instant leveeLe;

    @Column(name = "resolue_le")
    private Instant resolueLe;

    protected AlerteQualite() {
    }

    public AlerteQualite(UUID id, String modeleCode, String modeleVersion, String metrique,
                         double valeur, double seuil, String message) {
        this.id = id;
        this.modeleCode = modeleCode;
        this.modeleVersion = modeleVersion;
        this.metrique = metrique;
        this.valeur = valeur;
        this.seuil = seuil;
        this.message = message;
        this.leveeLe = Instant.now();
    }

    /** Cloture l'alerte apres recalibration ou retour dans les seuils. */
    public void resoudre() {
        if (resolueLe == null) {
            this.resolueLe = Instant.now();
        }
    }

    public boolean isOuverte() {
        return resolueLe == null;
    }

    public UUID getId() {
        return id;
    }

    public String getModeleCode() {
        return modeleCode;
    }

    public String getModeleVersion() {
        return modeleVersion;
    }

    public String getMetrique() {
        return metrique;
    }

    public double getValeur() {
        return valeur;
    }

    public double getSeuil() {
        return seuil;
    }

    public String getMessage() {
        return message;
    }

    public Instant getLeveeLe() {
        return leveeLe;
    }

    public Instant getResolueLe() {
        return resolueLe;
    }
}
