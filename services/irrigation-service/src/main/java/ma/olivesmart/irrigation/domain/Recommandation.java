package ma.olivesmart.irrigation.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import ma.olivesmart.common.domain.exception.DomainException;
import ma.olivesmart.common.domain.irrigation.DecisionHumaine;
import ma.olivesmart.common.domain.irrigation.IrrigationConstants;
import ma.olivesmart.common.domain.irrigation.ModeCalcul;
import ma.olivesmart.common.domain.irrigation.StatutRecommandation;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Recommandation d'irrigation et son cycle de vie.
 *
 * <p>Les transitions de statut suivent le BPMN de recommandation puis de
 * validation : une recommandation nait {@code EN_ATTENTE_VALIDATION} (ou
 * {@code BLOQUEE} si une regle de securite est bloquante), passe a
 * {@code VALIDEE}/{@code MODIFIEE}/{@code REJETEE} sur decision d'un agronome,
 * et enfin {@code APPLIQUEE} lorsque l'exploitant declare l'irrigation.</p>
 */
@Entity
@Table(name = "recommandation")
public class Recommandation {

    @Id
    private UUID id;

    @Column(name = "parcel_id", nullable = false)
    private UUID parcelId;

    @Column(name = "horizon_jours", nullable = false)
    private int horizonJours;

    @Column(name = "dose_mm", nullable = false)
    private double doseMm;

    @Column(name = "dose_brute_mm", nullable = false)
    private double doseBruteMm;

    @Column(name = "dose_validee_mm")
    private Double doseValideeMm;

    @Column(name = "volume_m3_ha", nullable = false)
    private double volumeM3Ha;

    @Column(name = "intervalle_bas_mm", nullable = false)
    private double intervalleBasMm;

    @Column(name = "intervalle_haut_mm", nullable = false)
    private double intervalleHautMm;

    @Column(name = "niveau_nominal", nullable = false)
    private boolean niveauNominal;

    @Column(name = "modele_code", nullable = false, length = 60)
    private String modeleCode;

    @Column(name = "version_modele", nullable = false, length = 40)
    private String versionModele;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode_calcul", nullable = false, length = 30)
    private ModeCalcul modeCalcul;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 30)
    private StatutRecommandation statut;

    @Column(name = "motif_blocage", length = 200)
    private String motifBlocage;

    @Column(name = "agronome_id")
    private UUID agronomeId;

    @Column(name = "decide_le")
    private Instant decideLe;

    @Column(name = "commentaire_decision", length = 500)
    private String commentaireDecision;

    @Column(name = "generee_le", nullable = false)
    private Instant genereeLe;
    @Column(name = "mise_a_jour_le", nullable = false)
    private Instant miseAJourLe;

    /** Source de la dose : ML (worker OLV-3) ou FAO_FALLBACK. */
    @Column(name = "prediction_source", nullable = false, length = 30)
    private String predictionSource = "FAO_FALLBACK";

    /** Motif du repli FAO-56, null quand la prediction vient du modele. */
    @Column(name = "fallback_reason", length = 200)
    private String fallbackReason;

    /** Horodatage du dernier releve de sonde effectivement utilise. */
    @Column(name = "input_measured_at")
    private Instant inputMeasuredAt;

    @ElementCollection
    @CollectionTable(name = "recommandation_entree",
            joinColumns = @JoinColumn(name = "recommandation_id"))
    @OrderColumn(name = "position")
    @Column(name = "entree_json", nullable = false, length = 2000)
    private List<String> vecteurJson;

    @ElementCollection
    @CollectionTable(name = "recommandation_regle",
            joinColumns = @JoinColumn(name = "recommandation_id"))
    @OrderColumn(name = "position")
    @Column(name = "regle", nullable = false, length = 60)
    private List<String> regles;

    @OneToMany(mappedBy = "recommandation", cascade = jakarta.persistence.CascadeType.ALL,
            orphanRemoval = true)
    @OrderBy("position ASC")
    private List<DecisionSecurite> decisions = new ArrayList<>();

    protected Recommandation() {
        // requis par JPA
    }

    public Recommandation(UUID id, UUID parcelId, int horizonJours, double doseBruteMm, double doseMm,
                          double intervalleBasMm, double intervalleHautMm, String modeleCode,
                          String versionModele, ModeCalcul modeCalcul, boolean niveauNominal,
                          List<String> vecteurJson, List<String> regles) {
        if (parcelId == null) {
            throw new DomainException("RECOMMANDATION_PARCEL_REQUISE",
                    "La parcelle est obligatoire");
        }
        if (!IrrigationConstants.isSupportedHorizon(horizonJours)) {
            throw new DomainException("RECOMMANDATION_HORIZON_INVALIDE",
                    "L'horizon doit valoir 3, 7 ou 14 jours");
        }
        if (doseMm < 0 || doseMm > IrrigationConstants.doseCapMm(horizonJours)) {
            throw new DomainException("RECOMMANDATION_DOSE_HORS_BORNES",
                    "La dose doit rester dans [0 ; 9 x horizon] mm");
        }
        this.id = id;
        this.parcelId = parcelId;
        this.horizonJours = horizonJours;
        this.doseBruteMm = doseBruteMm;
        this.doseMm = doseMm;
        this.volumeM3Ha = doseMm * IrrigationConstants.MM_TO_M3_PER_HA;
        this.intervalleBasMm = intervalleBasMm;
        this.intervalleHautMm = intervalleHautMm;
        this.modeleCode = modeleCode;
        this.versionModele = versionModele;
        this.modeCalcul = modeCalcul;
        this.niveauNominal = niveauNominal;
        this.vecteurJson = new ArrayList<>(vecteurJson);
        this.regles = new ArrayList<>(regles);
        this.statut = StatutRecommandation.EN_ATTENTE_VALIDATION;
        Instant now = Instant.now();
        this.genereeLe = now;
        this.miseAJourLe = now;
    }

    /**
     * Renseigne la provenance de la prediction.
     *
     * @param source         ML ou FAO_FALLBACK
     * @param fallbackReason motif du repli, null si la prediction vient du modele
     * @param measuredAt     horodatage du releve de sonde utilise
     */
    public void tracerPrediction(String source, String fallbackReason, Instant measuredAt) {
        this.predictionSource = source;
        this.fallbackReason = fallbackReason;
        this.inputMeasuredAt = measuredAt;
    }

    /** Trace l'evaluation d'une regle de securite, dans l'ordre d'application. */    public DecisionSecurite addDecision(String regle, String resultat, String detail) {
        DecisionSecurite decision = new DecisionSecurite(UUID.randomUUID(), this, regle, resultat,
                detail, decisions.size());
        decisions.add(decision);
        return decision;
    }

    /** Bloque la recommandation ; aucune dose n'est alors diffusable. */
    public void bloquer(String motif) {
        if (statut != StatutRecommandation.EN_ATTENTE_VALIDATION) {
            throw new DomainException("RECOMMANDATION_STATUT_INVALIDE",
                    "Seule une recommandation en attente peut etre bloquee (statut actuel : " + statut + ")");
        }
        this.statut = StatutRecommandation.BLOQUEE;
        this.motifBlocage = motif;
        this.miseAJourLe = Instant.now();
    }

    /**
     * Enregistre la decision d'un agronome.
     *
     * @param agronomeId   identite du decideur
     * @param decision     VALIDEE, MODIFIEE ou REJETEE
     * @param doseModifieeMm dose retenue pour MODIFIEE ; ignorée sinon
     * @param commentaire  justification libre
     */
    public void decider(UUID agronomeId, DecisionHumaine decision, Double doseModifieeMm,
                        String commentaire) {
        if (statut != StatutRecommandation.EN_ATTENTE_VALIDATION) {
            throw new DomainException("RECOMMANDATION_STATUT_INVALIDE",
                    "La recommandation doit etre en attente de validation (statut actuel : " + statut + ")");
        }
        if (agronomeId == null) {
            throw new DomainException("RECOMMANDATION_AGRONOME_REQUIS",
                    "L'agronome decideur est obligatoire");
        }
        switch (decision) {
            case VALIDEE -> {
                this.statut = StatutRecommandation.VALIDEE;
                this.doseValideeMm = this.doseMm;
            }
            case MODIFIEE -> {
                if (doseModifieeMm == null || doseModifieeMm < 0
                        || doseModifieeMm > IrrigationConstants.doseCapMm(horizonJours)) {
                    throw new DomainException("RECOMMANDATION_DOSE_HORS_BORNES",
                            "La dose modifiee doit rester dans [0 ; 9 x horizon] mm");
                }
                this.statut = StatutRecommandation.MODIFIEE;
                this.doseValideeMm = doseModifieeMm;
            }
            case REJETEE -> {
                this.statut = StatutRecommandation.REJETEE;
                this.doseValideeMm = null;
            }
            default -> throw new DomainException("RECOMMANDATION_DECISION_INVALIDE",
                    "Decision inconnue : " + decision);
        }
        this.agronomeId = agronomeId;
        this.commentaireDecision = commentaire;
        this.decideLe = Instant.now();
        this.miseAJourLe = this.decideLe;
    }

    /** Marque la recommandation comme appliquee sur le terrain. */
    public void marquerAppliquee() {
        if (statut != StatutRecommandation.VALIDEE && statut != StatutRecommandation.MODIFIEE) {
            throw new DomainException("RECOMMANDATION_STATUT_INVALIDE",
                    "Seule une recommandation validee peut etre appliquee (statut actuel : " + statut + ")");
        }
        this.statut = StatutRecommandation.APPLIQUEE;
        this.miseAJourLe = Instant.now();
    }

    /** Dose effectivement retenue pour l'application, en millimetres. */
    public double doseRetenueMm() {
        return doseValideeMm == null ? doseMm : doseValideeMm;
    }

    public UUID getId() {
        return id;
    }

    public UUID getParcelId() {
        return parcelId;
    }

    public int getHorizonJours() {
        return horizonJours;
    }

    public double getDoseMm() {
        return doseMm;
    }

    public double getDoseBruteMm() {
        return doseBruteMm;
    }

    public Double getDoseValideeMm() {
        return doseValideeMm;
    }

    public double getVolumeM3Ha() {
        return volumeM3Ha;
    }

    public double getIntervalleBasMm() {
        return intervalleBasMm;
    }

    public double getIntervalleHautMm() {
        return intervalleHautMm;
    }

    public boolean isNiveauNominal() {
        return niveauNominal;
    }

    public String getModeleCode() {
        return modeleCode;
    }

    public String getVersionModele() {
        return versionModele;
    }

    public ModeCalcul getModeCalcul() {
        return modeCalcul;
    }

    public StatutRecommandation getStatut() {
        return statut;
    }

    public String getMotifBlocage() {
        return motifBlocage;
    }

    public UUID getAgronomeId() {
        return agronomeId;
    }

    public Instant getDecideLe() {
        return decideLe;
    }

    public String getCommentaireDecision() {
        return commentaireDecision;
    }

    public Instant getGenereeLe() {
        return genereeLe;
    }

    public Instant getMiseAJourLe() {
        return miseAJourLe;
    }

    public List<String> getVecteurJson() {
        return List.copyOf(vecteurJson);
    }

    public List<String> getRegles() {
        return List.copyOf(regles);
    }

    public List<DecisionSecurite> getDecisions() {
        return List.copyOf(decisions);
    }

    public String getPredictionSource() {
        return predictionSource;
    }

    public String getFallbackReason() {
        return fallbackReason;
    }

    public Instant getInputMeasuredAt() {
        return inputMeasuredAt;
    }
}
