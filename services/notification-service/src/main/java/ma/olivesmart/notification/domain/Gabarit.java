package ma.olivesmart.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Map;
import java.util.UUID;

/**
 * Gabarit de message par type d'alerte et par canal.
 *
 * <p>Les variables du gabarit sont ecrites entre accolades ({@code {dose}},
 * {@code {parcelle}}) et substituees au moment de l'envoi.</p>
 */
@Entity
@Table(name = "gabarit")
public class Gabarit {

    @Id
    private UUID id;

    @Column(name = "code", nullable = false, length = 64)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(name = "canal", nullable = false, length = 16)
    private Canal canal;

    @Column(name = "sujet", length = 160)
    private String sujet;

    @Column(name = "corps", nullable = false, length = 2000)
    private String corps;

    protected Gabarit() {
    }

    public Gabarit(UUID id, String code, Canal canal, String sujet, String corps) {
        this.id = id;
        this.code = code;
        this.canal = canal;
        this.sujet = sujet;
        this.corps = corps;
    }

    /**
     * Substitue les variables d'un message.
     *
     * @param values variables par nom
     * @return corps du message rempli
     */
    public String rendre(Map<String, String> values) {
        String rendered = corps;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            rendered = rendered.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        return rendered;
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public Canal getCanal() {
        return canal;
    }

    public String getSujet() {
        return sujet;
    }

    public String getCorps() {
        return corps;
    }
}
