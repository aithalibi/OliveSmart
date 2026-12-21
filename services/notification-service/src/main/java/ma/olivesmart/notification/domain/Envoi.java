package ma.olivesmart.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Tentative d'envoi d'une alerte vers un destinataire sur un canal. */
@Entity
@Table(name = "envoi")
public class Envoi {

    @Id
    private UUID id;

    @Column(name = "alerte_id", nullable = false)
    private UUID alerteId;

    @Column(name = "user_id")
    private UUID utilisateurId;

    @Enumerated(EnumType.STRING)
    @Column(name = "canal", nullable = false, length = 16)
    private Canal canal;

    @Column(name = "destinataire", nullable = false, length = 160)
    private String destinataire;

    @Column(name = "sujet", length = 160)
    private String sujet;

    @Column(name = "corps", nullable = false, length = 2000)
    private String corps;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 16)
    private StatutEnvoi statut;

    @Column(name = "tentatives", nullable = false)
    private int tentatives;

    @Column(name = "erreur", length = 500)
    private String erreur;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "envoye_le")
    private Instant envoyeLe;

    protected Envoi() {
    }

    public Envoi(UUID id, UUID alerteId, UUID utilisateurId, Canal canal, String destinataire,
                 String sujet, String corps) {
        this.id = id;
        this.alerteId = alerteId;
        this.utilisateurId = utilisateurId;
        this.canal = canal;
        this.destinataire = destinataire;
        this.sujet = sujet;
        this.corps = corps;
        this.statut = StatutEnvoi.EN_ATTENTE;
        this.tentatives = 0;
        this.creeLe = Instant.now();
    }

    /** Consigne un envoi reussi. */
    public void marquerEnvoye() {
        this.statut = StatutEnvoi.ENVOYE;
        this.tentatives++;
        this.envoyeLe = Instant.now();
        this.erreur = null;
    }

    /**
     * Consigne un echec et laisse l'envoi reessayable.
     *
     * @param motif cause technique de l'echec
     * @param maxTentatives nombre de tentatives au-dela duquel on abandonne
     */
    public void marquerEchec(String motif, int maxTentatives) {
        this.tentatives++;
        this.erreur = motif;
        this.statut = tentatives >= maxTentatives ? StatutEnvoi.ABANDONNE : StatutEnvoi.ECHEC;
    }

    public boolean isTermine() {
        return statut == StatutEnvoi.ENVOYE || statut == StatutEnvoi.ABANDONNE;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAlerteId() {
        return alerteId;
    }

    public UUID getUtilisateurId() {
        return utilisateurId;
    }

    public Canal getCanal() {
        return canal;
    }

    public String getDestinataire() {
        return destinataire;
    }

    public String getSujet() {
        return sujet;
    }

    public String getCorps() {
        return corps;
    }

    public StatutEnvoi getStatut() {
        return statut;
    }

    public int getTentatives() {
        return tentatives;
    }

    public String getErreur() {
        return erreur;
    }

    public Instant getCreeLe() {
        return creeLe;
    }

    public Instant getEnvoyeLe() {
        return envoyeLe;
    }
}
