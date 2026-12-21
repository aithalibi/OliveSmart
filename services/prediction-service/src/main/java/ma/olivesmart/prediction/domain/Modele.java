package ma.olivesmart.prediction.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Modele de prevision de dose, identifie par un code stable (lstm-h7, tcn-h7, fao56...). */
@Entity
@Table(name = "modele")
public class Modele {

    @Id
    private UUID id;

    @Column(name = "code", nullable = false, unique = true, length = 64)
    private String code;

    @Column(name = "libelle", nullable = false, length = 160)
    private String libelle;

    @Column(name = "horizon_jours", nullable = false)
    private int horizonJours;

    @Column(name = "famille", nullable = false, length = 40)
    private String famille;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    protected Modele() {
    }

    public Modele(UUID id, String code, String libelle, int horizonJours, String famille, String description) {
        this.id = id;
        this.code = code;
        this.libelle = libelle;
        this.horizonJours = horizonJours;
        this.famille = famille;
        this.description = description;
        this.creeLe = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getLibelle() {
        return libelle;
    }

    public int getHorizonJours() {
        return horizonJours;
    }

    public String getFamille() {
        return famille;
    }

    public String getDescription() {
        return description;
    }

    public Instant getCreeLe() {
        return creeLe;
    }
}
