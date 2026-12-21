package ma.olivesmart.irrigation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.UUID;

/** Trace d'evaluation d'une regle de securite sur une recommandation. */
@Entity
@Table(name = "decision_securite")
public class DecisionSecurite {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recommandation_id", nullable = false)
    private Recommandation recommandation;

    @Column(name = "regle", nullable = false, length = 60)
    private String regle;

    @Column(name = "resultat", nullable = false, length = 20)
    private String resultat;

    @Column(name = "detail", length = 300)
    private String detail;

    @Column(name = "position", nullable = false)
    private int position;

    protected DecisionSecurite() {
        // requis par JPA
    }

    DecisionSecurite(UUID id, Recommandation recommandation, String regle, String resultat,
                     String detail, int position) {
        this.id = id;
        this.recommandation = recommandation;
        this.regle = regle;
        this.resultat = resultat;
        this.detail = detail;
        this.position = position;
    }

    public UUID getId() {
        return id;
    }

    public String getRegle() {
        return regle;
    }

    public String getResultat() {
        return resultat;
    }

    public String getDetail() {
        return detail;
    }

    public int getPosition() {
        return position;
    }
}
