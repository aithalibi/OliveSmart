package ma.olivesmart.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Alerte metier a notifier.
 *
 * <p>Une alerte est traitee independamment de ses envois : si aucun abonne
 * n'existe pour son type, elle reste en attente sans echouer.</p>
 */
@Entity
@Table(name = "alerte")
public class Alerte {

    @Id
    private UUID id;

    @Column(name = "type_alerte", nullable = false, length = 64)
    private String typeAlerte;

    @Column(name = "parcel_id")
    private UUID parcelId;

    @Column(name = "gravite", nullable = false, length = 16)
    private String gravite;

    @Column(name = "titre", nullable = false, length = 160)
    private String titre;

    @Column(name = "message", nullable = false, length = 1000)
    private String message;

    @Column(name = "variables", length = 2000)
    private String variables;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "traitee_le")
    private Instant traiteeLe;

    protected Alerte() {
    }

    public Alerte(UUID id, String typeAlerte, UUID parcelId, String gravite, String titre,
                  String message) {
        this.id = id;
        this.typeAlerte = typeAlerte;
        this.parcelId = parcelId;
        this.gravite = gravite;
        this.titre = titre;
        this.message = message;
        this.creeLe = Instant.now();
    }

    /** Marque l'alerte comme traitee apres emission des envois. */
    public void marquerTraitee() {
        this.traiteeLe = Instant.now();
    }

    /** Fige les variables de substitution recues avec l'evenement. */
    public void definirVariables(String variables) {
        this.variables = variables;
    }

    public boolean isTraitee() {
        return traiteeLe != null;
    }

    public static String typeFor(String routingKey) {
        int index = routingKey.lastIndexOf('.');
        return index < 0 ? routingKey : routingKey.substring(index + 1);
    }

    public UUID getId() {
        return id;
    }

    public String getTypeAlerte() {
        return typeAlerte;
    }

    public UUID getParcelId() {
        return parcelId;
    }

    public String getGravite() {
        return gravite;
    }

    public String getTitre() {
        return titre;
    }

    public String getMessage() {
        return message;
    }

    public String getVariables() {
        return variables;
    }

    public Instant getCreeLe() {
        return creeLe;
    }

    public Instant getTraiteeLe() {
        return traiteeLe;
    }
}
