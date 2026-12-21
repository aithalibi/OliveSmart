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
 * Abonnement d'un utilisateur a un type de notification sur un canal donne.
 *
 * <p>Le service ne suppose aucun canal : un utilisateur peut recevoir une meme
 * alerte par e-mail et par WhatsApp, chaque abonnement portant ses propres
 * preferences.</p>
 */
@Entity
@Table(name = "abonnement")
public class Abonnement {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID utilisateurId;

    @Column(name = "type_alerte", nullable = false, length = 64)
    private String typeAlerte;

    @Enumerated(EnumType.STRING)
    @Column(name = "canal", nullable = false, length = 16)
    private Canal canal;

    @Column(name = "adresse", nullable = false, length = 160)
    private String adresse;

    @Column(name = "actif", nullable = false)
    private boolean actif;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    protected Abonnement() {
    }

    public Abonnement(UUID id, UUID utilisateurId, String typeAlerte, Canal canal, String adresse) {
        this.id = id;
        this.utilisateurId = utilisateurId;
        this.typeAlerte = typeAlerte;
        this.canal = canal;
        this.adresse = adresse;
        this.actif = true;
        this.creeLe = Instant.now();
    }

    /** Desactive l'abonnement sans le supprimer, pour garder la tracabilite. */
    public void desactiver() {
        this.actif = false;
    }

    /** Reactive un abonnement desactive. */
    public void activer() {
        this.actif = true;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUtilisateurId() {
        return utilisateurId;
    }

    public String getTypeAlerte() {
        return typeAlerte;
    }

    public Canal getCanal() {
        return canal;
    }

    public String getAdresse() {
        return adresse;
    }

    public boolean isActif() {
        return actif;
    }

    public Instant getCreeLe() {
        return creeLe;
    }
}
