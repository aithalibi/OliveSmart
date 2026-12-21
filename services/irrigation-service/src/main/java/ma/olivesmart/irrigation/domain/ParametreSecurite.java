package ma.olivesmart.irrigation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import ma.olivesmart.common.domain.exception.DomainException;
import ma.olivesmart.common.domain.irrigation.CodeRegleSecurite;

import java.util.UUID;

/**
 * Parametre d'une regle de securite, administrable sans redeploiement.
 *
 * <p>Le plafond de dose depend de l'horizon : {@code PLAFOND_DOSE} porte la
 * valeur {@code 9} (mm/jour) et {@code SONDE_PERIMEE} la valeur {@code 3}
 * (jours).</p>
 */
@Entity
@Table(name = "parametre_securite")
public class ParametreSecurite {

    @Id
    private UUID id;

    @Column(name = "code", nullable = false, length = 40)
    private String code;

    @Column(name = "horizon_jours", nullable = false)
    private int horizonJours;

    @Column(name = "valeur", nullable = false)
    private double valeur;

    protected ParametreSecurite() {
        // requis par JPA
    }

    public ParametreSecurite(UUID id, CodeRegleSecurite regle, int horizonJours, double valeur) {
        if (regle == null) {
            throw new DomainException("PARAMETRE_CODE_REQUIS", "Le code de regle est obligatoire");
        }
        if (horizonJours <= 0) {
            throw new DomainException("PARAMETRE_HORIZON_INVALIDE",
                    "L'horizon du parametre doit etre strictement positif");
        }
        if (!Double.isFinite(valeur) || valeur < 0) {
            throw new DomainException("PARAMETRE_VALEUR_INVALIDE",
                    "La valeur du parametre doit etre positive ou nulle");
        }
        this.id = id;
        this.code = regle.name();
        this.horizonJours = horizonJours;
        this.valeur = valeur;
    }

    public void update(double valeur) {
        if (!Double.isFinite(valeur) || valeur < 0) {
            throw new DomainException("PARAMETRE_VALEUR_INVALIDE",
                    "La valeur du parametre doit etre positive ou nulle");
        }
        this.valeur = valeur;
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public int getHorizonJours() {
        return horizonJours;
    }

    public double getValeur() {
        return valeur;
    }
}
