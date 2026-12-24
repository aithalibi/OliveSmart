package ma.olivesmart.irrigation.application;

import ma.olivesmart.common.domain.exception.DomainException;
import ma.olivesmart.common.domain.irrigation.CodeRegleSecurite;
import ma.olivesmart.common.domain.irrigation.DecisionHumaine;
import ma.olivesmart.common.domain.irrigation.IrrigationConstants;
import ma.olivesmart.common.domain.irrigation.ModeCalcul;
import ma.olivesmart.common.domain.irrigation.ResultatRegle;
import ma.olivesmart.common.domain.irrigation.StatutRecommandation;
import ma.olivesmart.common.messaging.EventPublisher;
import ma.olivesmart.common.messaging.event.IrrigationApplicationEvent;
import ma.olivesmart.common.messaging.event.RecommendationDecisionEvent;
import ma.olivesmart.common.web.security.CurrentUser;
import ma.olivesmart.irrigation.api.IrrigationDtos.ApplicationRequest;
import ma.olivesmart.irrigation.api.IrrigationDtos.ApplicationView;
import ma.olivesmart.irrigation.api.IrrigationDtos.DecisionRequest;
import ma.olivesmart.irrigation.api.IrrigationDtos.ModelStatusView;
import ma.olivesmart.irrigation.api.IrrigationDtos.ParcelScheduleView;
import ma.olivesmart.irrigation.api.IrrigationDtos.RecommendationRequest;
import ma.olivesmart.irrigation.api.IrrigationDtos.RecommendationTraceView;
import ma.olivesmart.irrigation.api.IrrigationDtos.RecommendationView;
import ma.olivesmart.irrigation.api.IrrigationDtos.SafetyParameterUpdate;
import ma.olivesmart.irrigation.api.IrrigationDtos.SafetyParameterView;
import ma.olivesmart.irrigation.api.IrrigationDtos.WaterBalanceView;
import ma.olivesmart.irrigation.application.predictor.MlPredictor;
import ma.olivesmart.irrigation.application.predictor.Predictor;
import ma.olivesmart.irrigation.application.SignalCollector.SignalsView;
import ma.olivesmart.irrigation.domain.BilanHydrique;
import ma.olivesmart.irrigation.domain.DoseComputation;
import ma.olivesmart.irrigation.domain.IrrigationAppliqueeEntity;
import ma.olivesmart.irrigation.domain.ParcelSignals;
import ma.olivesmart.irrigation.domain.ParametreSecurite;
import ma.olivesmart.irrigation.domain.Recommandation;
import ma.olivesmart.irrigation.infrastructure.IrrigationAppliqueeRepository;
import ma.olivesmart.irrigation.infrastructure.ParcelContext;
import ma.olivesmart.irrigation.infrastructure.ParcelPort;
import ma.olivesmart.irrigation.infrastructure.ParcelSnapshot;
import ma.olivesmart.irrigation.infrastructure.ParametreSecuriteRepository;
import ma.olivesmart.irrigation.infrastructure.ProbeSnapshot;
import ma.olivesmart.irrigation.infrastructure.RecommandationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Orchestration du cycle de vie des recommandations d'irrigation.
 *
 * <p>Enchainement nominal (BPMN 2) : collecte des signaux, controle de fraicheur
 * de la sonde, bilan hydrique, prediction, plafonnement, persistance puis
 * notification de l'agronome. Une sonde perimee au-dela de
 * {@link IrrigationConstants#PROBE_MAX_AGE_DAYS} jours bloque la recommandation
 * au lieu de la degrader.</p>
 */
@Service
@Transactional
public class IrrigationService {

    private final SignalCollector signalCollector;
    private final DoseCalculator doseCalculator;
    private final RecommandationRepository recommendations;
    private final IrrigationAppliqueeRepository applications;
    private final ParametreSecuriteRepository parameters;
    private final ParcelPort parcelPort;
    private final List<Predictor> predictors;
    private final EventPublisher events;

    public IrrigationService(SignalCollector signalCollector, DoseCalculator doseCalculator,
                             RecommandationRepository recommendations,
                             IrrigationAppliqueeRepository applications,
                             ParametreSecuriteRepository parameters,
                             ParcelPort parcelPort,
                             List<Predictor> predictors,
                             EventPublisher events) {
        this.signalCollector = signalCollector;
        this.doseCalculator = doseCalculator;
        this.recommendations = recommendations;
        this.applications = applications;
        this.parameters = parameters;
        this.parcelPort = parcelPort;
        this.predictors = List.copyOf(predictors);
        this.events = events;
    }

    /**
     * Emet une recommandation de dose pour une parcelle.
     *
     * @param request       parcelle et horizon demande
     * @param correlationId identifiant de correlation de la requete
     * @return recommandation persistee
     */
    public RecommendationView recommend(RecommendationRequest request, String correlationId) {
        UUID parcelId = request.parcelId();
        int horizon = request.horizonDays() == null
                ? IrrigationConstants.DEFAULT_HORIZON : request.horizonDays();
        if (!IrrigationConstants.isSupportedHorizon(horizon)) {
            throw new DomainException("RECOMMANDATION_HORIZON_INVALIDE",
                    "horizonDays doit valoir 3, 7 ou 14.");
        }
        ensureParcelExists(parcelId);

        Instant now = Instant.now();
        ParcelSignals signals = signalCollector.collect(parcelId, horizon, now);
        Predictor predictor = selectPredictor(horizon);
        DoseComputation computation = doseCalculator.compute(signals, predictor);

        List<String> appliedRules = new ArrayList<>(computation.flags());
        ModeCalcul modeCalcul = signals.isDegraded() ? ModeCalcul.DEGRADE_FAO_SONDE : ModeCalcul.NOMINAL;
        Recommandation recommandation = new Recommandation(UUID.randomUUID(), parcelId, horizon,
                computation.rawDoseMm(), computation.doseMm(), computation.intervalLow(),
                computation.intervalHigh(), predictor.code(), predictor.version(), modeCalcul,
                !signals.isDegraded(), inputTrace(signals, computation), appliedRules);

        boolean fromMl = predictor instanceof MlPredictor ml
                && ml.lastPrediction().isPresent();
        recommandation.tracerPrediction(fromMl ? "ML" : "FAO_FALLBACK",
                fromMl ? null : "Worker ML indisponible ou sans dose exploitable",
                signals.probe().measuredAt());

        int probeMaxAge = parameterValue(CodeRegleSecurite.SONDE_PERIMEE, horizon,
                IrrigationConstants.PROBE_MAX_AGE_DAYS);
        boolean probeBlocking = signals.sensorStale() || probeAgeDays(signals) > probeMaxAge;
        recommandation.addDecision(CodeRegleSecurite.SONDE_PERIMEE.name(),
                probeBlocking ? ResultatRegle.BLOQUANTE.name() : ResultatRegle.PASSEE.name(),
                "age de la sonde : " + probeAgeDays(signals) + " jour(s), seuil " + probeMaxAge);

        double cap = parameterValue(CodeRegleSecurite.PLAFOND_DOSE, horizon,
                IrrigationConstants.MAX_MM_PER_DAY) * horizon;
        boolean capped = computation.rawDoseMm() > cap;
        recommandation.addDecision(CodeRegleSecurite.PLAFOND_DOSE.name(),
                capped ? ResultatRegle.AJUSTEE.name() : ResultatRegle.PASSEE.name(),
                "dose brute " + computation.rawDoseMm() + " mm, plafond " + cap + " mm");

        boolean needsValidation = true;
        recommandation.addDecision(CodeRegleSecurite.VALIDATION_HUMAINE.name(),
                needsValidation ? ResultatRegle.AJUSTEE.name() : ResultatRegle.PASSEE.name(),
                "une recommandation reste en attente jusqu'a la decision d'un agronome");

        if (probeBlocking) {
            recommandation.bloquer("Sonde perimee : age superieur a " + probeMaxAge + " jour(s)");
        }
        Recommandation saved = recommendations.save(recommandation);
        return RecommendationView.of(saved);
    }

    /**
     * Historique des recommandations, filtrable par parcelle et par statut.
     *
     * @param parcelId parcelle demandee, facultative
     * @param status   statut demande, facultatif
     * @return recommandations du plus recent au plus ancien
     */
    @Transactional(readOnly = true)
    public List<RecommendationView> list(UUID parcelId, StatutRecommandation status) {
        List<Recommandation> found;
        if (parcelId != null && status != null) {
            found = recommendations.findByParcelIdAndStatutOrderByGenereeLeDesc(parcelId, status);
        } else if (parcelId != null) {
            found = recommendations.findByParcelIdOrderByGenereeLeDesc(parcelId);
        } else if (status != null) {
            found = recommendations.findByStatutOrderByGenereeLeDesc(status);
        } else {
            found = recommendations.findAllByOrderByGenereeLeDesc();
        }
        return found.stream().map(RecommendationView::of).toList();
    }

    @Transactional(readOnly = true)
    public RecommendationView find(UUID id) {
        return RecommendationView.of(require(id));
    }

    /** Trace complete : entrees, regles et decisions de securite. */
    @Transactional(readOnly = true)
    public RecommendationTraceView trace(UUID id) {
        return RecommendationTraceView.of(require(id));
    }

    /**
     * Enregistre la decision d'un agronome.
     *
     * @param id            recommandation concernee
     * @param request       decision, dose eventuelle et commentaire
     * @param correlationId identifiant de correlation
     * @return recommandation mise a jour
     */
    public RecommendationView decide(UUID id, DecisionRequest request, String correlationId) {
        if (!CurrentUser.hasRole("AGRONOME") && !CurrentUser.hasRole("ADMIN")) {
            throw new DomainException("RECOMMANDATION_FORBIDDEN",
                    "Seul un agronome peut decider d'une recommandation");
        }
        Recommandation recommandation = require(id);
        recommandation.decider(CurrentUser.requireId(), request.decision(), request.doseMm(),
                request.commentaire());
        Recommandation saved = recommendations.save(recommandation);

        // Publie apres persistance : un echec de broker ne remet pas la decision en cause.
        events.publishRecommendationDecision(new RecommendationDecisionEvent(
                events.newEventId(),
                saved.getId(),
                saved.getParcelId(),
                saved.getStatut().name(),
                saved.doseRetenueMm(),
                saved.getAgronomeId(),
                saved.getCommentaireDecision(),
                saved.getDecideLe()));
        return RecommendationView.of(saved);
    }

    /**
     * Declare une irrigation appliquee sur le terrain.
     *
     * @param request       parcelle, duree, debit et recommandation suivie
     * @param correlationId identifiant de correlation
     * @return application persistee
     */
    public ApplicationView declareApplication(ApplicationRequest request, String correlationId) {
        double areaHa = parcelAreaHa(request.parcelId());
        IrrigationAppliqueeEntity application = new IrrigationAppliqueeEntity(UUID.randomUUID(),
                request.parcelId(), request.recommendationId(), request.startedAt(),
                request.durationMin(), request.flowM3h(), areaHa, CurrentUser.requireId());
        IrrigationAppliqueeEntity saved = applications.save(application);

        if (request.recommendationId() != null) {
            recommendations.findById(request.recommendationId()).ifPresent(r -> {
                r.marquerAppliquee();
                recommendations.save(r);
            });
        }

        events.publishIrrigationApplication(new IrrigationApplicationEvent(
                events.newEventId(),
                saved.getId(),
                saved.getParcelId(),
                saved.getRecommandationId(),
                saved.getDebut(),
                saved.getDureeMin(),
                saved.getDebitM3h(),
                saved.getVolumeM3(),
                saved.getMmEquivalent(),
                saved.getDeclareePar()));
        return ApplicationView.of(saved);
    }

    @Transactional(readOnly = true)
    public List<ApplicationView> applications(UUID parcelId) {
        List<IrrigationAppliqueeEntity> found = parcelId == null
                ? applications.findAllByOrderByDebutDesc()
                : applications.findByParcelIdOrderByDebutDesc(parcelId);
        return found.stream().map(ApplicationView::of).toList();
    }

    /** Parametres de securite administrables. */
    @Transactional(readOnly = true)
    public List<SafetyParameterView> safetyRules() {
        return parameters.findAllByOrderByCodeAscHorizonJoursAsc().stream()
                .map(SafetyParameterView::of)
                .toList();
    }

    /**
     * Met a jour un parametre de securite ; absent, il est cree.
     *
     * @param request code, horizon et valeur
     * @return parametre enregistre
     */
    public SafetyParameterView updateSafetyRule(SafetyParameterUpdate request) {
        if (!CurrentUser.hasRole("ADMIN") && !CurrentUser.hasRole("ML_ENGINEER")) {
            throw new DomainException("PARAMETRE_FORBIDDEN",
                    "Seul un administrateur ou un ingenieur ML peut modifier les regles de securite");
        }
        if (!IrrigationConstants.isSupportedHorizon(request.horizonDays())) {
            throw new DomainException("PARAMETRE_HORIZON_INVALIDE",
                    "L'horizon doit valoir 3, 7 ou 14 jours");
        }
        CodeRegleSecurite regle;
        try {
            regle = CodeRegleSecurite.valueOf(request.code());
        } catch (IllegalArgumentException e) {
            throw new DomainException("PARAMETRE_CODE_INCONNU", "Regle inconnue : " + request.code());
        }
        ParametreSecurite parametre = parameters
                .findByCodeAndHorizonJours(regle.name(), request.horizonDays())
                .orElseGet(() -> new ParametreSecurite(UUID.randomUUID(), regle,
                        request.horizonDays(), request.value()));
        parametre.update(request.value());
        return SafetyParameterView.of(parameters.save(parametre));
    }

    /**
     * Reconstitue le bilan hydrique FAO-56 d'une parcelle sur une fenetre de
     * jours terminee la veille.
     *
     * @param parcelId    parcelle concernee
     * @param windowDays  nombre de jours de la fenetre (7 par defaut)
     * @return bilan hydrique et dose cible
     */
    @Transactional(readOnly = true)
    public WaterBalanceView waterBalance(UUID parcelId, Integer windowDays) {
        int window = windowDays == null || windowDays <= 0 ? IrrigationConstants.DEFAULT_HORIZON : windowDays;
        LocalDate to = LocalDate.now().minusDays(1);
        LocalDate from = to.minusDays(window - 1L);
        ensureParcelExists(parcelId);

        ParcelSignals signals = signalCollector.collectHistory(parcelId, from, window);
        ParcelContext context = parcelContext(parcelId);
        double eta = context == null ? 0.9 : context.eta();
        double dStar = context == null ? IrrigationConstants.D_STAR_MM : context.dStarMm();

        List<Double> daily = new ArrayList<>();
        double deficit = 0.0;
        for (var day : signals.weather()) {
            double kc = context == null ? 1.0 : context.kc();
            deficit = Math.max(0.0, deficit + (day.et0Mm() * kc) - day.rainMm());
            daily.add(round2(deficit));
        }
        double target = BilanHydrique.cibleMm(deficit, signals.et0SumMm(), signals.rainSumMm(),
                dStar, eta);
        return WaterBalanceView.of(new BilanHydrique(parcelId, from, to, deficit,
                round2(signals.rainSumMm()), round2(signals.et0SumMm()), dStar, eta,
                round2(target), daily));
    }

    /**
     * Vue consolidee du planning : pour chaque parcelle fournie, derniere
     * recommandation, bilan hydrique de la fenetre et etat de la sonde.
     *
     * @param parcelIds parcelles a agreger
     * @param windowDays profondeur du bilan hydrique (7 par defaut)
     * @return une ligne par parcelle, sans exception si une source est muette
     */
    @Transactional(readOnly = true)
    public List<ParcelScheduleView> schedule(List<UUID> parcelIds, Integer windowDays) {
        if (parcelIds == null || parcelIds.isEmpty()) {
            return List.of();
        }
        return parcelIds.stream().map(id -> scheduleOne(id, windowDays)).toList();
    }

    private ParcelScheduleView scheduleOne(UUID parcelId, Integer windowDays) {
        ParcelContext context;
        try {
            context = parcelPort.context(parcelId);
        } catch (RuntimeException e) {
            context = null;
        }

        Recommandation last = recommendations.findByParcelIdOrderByGenereeLeDesc(parcelId).stream()
                .findFirst()
                .orElse(null);

        BilanHydrique balance;
        try {
            WaterBalanceView view = waterBalance(parcelId, windowDays);
            List<Double> daily = view.dailyDeficitMm();
            balance = new BilanHydrique(view.parcelId(), view.from(), view.to(), view.deficitDrMm(),
                    view.rainPeMm(), view.etcSumMm(), view.dStarMm(), view.eta(), view.targetMm(),
                    daily == null ? List.of() : daily);
        } catch (RuntimeException e) {
            balance = null;
        }

        boolean stale;
        try {
            SignalsView signals = signalCollector.collectView(parcelId,
                    last == null ? IrrigationConstants.DEFAULT_HORIZON : last.getHorizonJours(),
                    Instant.now());
            stale = signals.sensorStale() || signals.weatherStale();
        } catch (RuntimeException e) {
            stale = true;
        }
        Double stress = null;
        if (balance != null && balance.dEtoileMm() > 0) {
            stress = round2(balance.deficitDrMm() / balance.dEtoileMm());
        }

        return new ParcelScheduleView(
                parcelId,
                context == null ? null : context.parcelName(),
                last == null ? null : last.getHorizonJours(),
                last == null ? null : last.getStatut().name(),
                last == null ? 0.0 : last.getDoseMm(),
                last == null ? 0.0 : last.getIntervalleBasMm(),
                last == null ? 0.0 : last.getIntervalleHautMm(),
                balance == null ? null : round2(balance.deficitDrMm()),
                balance == null ? null : balance.dEtoileMm(),
                balance == null ? null : round2(balance.cibleMm()),
                stress,
                stale,
                last == null ? null : last.getModeleCode());
    }

    private Recommandation require(UUID id) {
        return recommendations.findById(id)
                .orElseThrow(() -> new DomainException("RECOMMANDATION_NOT_FOUND",
                        "Recommandation introuvable : " + id));
    }

    private void ensureParcelExists(UUID parcelId) {
        ParcelSnapshot snapshot = parcelPort.fetch(parcelId);
        if (snapshot != null && snapshot.known() && !snapshot.exists()) {
            throw new DomainException("RECOMMANDATION_PARCEL_NOT_FOUND",
                    "Parcelle inconnue : " + parcelId);
        }
    }

    private double parcelAreaHa(UUID parcelId) {
        ParcelSnapshot snapshot = parcelPort.fetch(parcelId);
        if (snapshot == null || !snapshot.known() || !snapshot.exists() || snapshot.areaHa() <= 0) {
            throw new DomainException("IRRIGATION_PARCEL_NOT_FOUND",
                    "Parcelle inconnue ou surface indisponible : " + parcelId);
        }
        return snapshot.areaHa();
    }

    private ParcelContext parcelContext(UUID parcelId) {
        try {
            return parcelPort.context(parcelId);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private UUID agronomistId(UUID parcelId) {
        ParcelContext context = parcelContext(parcelId);
        return context == null ? null : context.agronomistId();
    }

    private int parameterValue(CodeRegleSecurite regle, int horizon, double fallback) {
        return parameters.findByCodeAndHorizonJours(regle.name(), horizon)
                .map(p -> (int) Math.round(p.getValeur()))
                .orElse((int) Math.round(fallback));
    }

    private static long probeAgeDays(ParcelSignals signals) {
        ProbeSnapshot probe = signals.probe();
        if (probe == null || probe.measuredAt() == null) {
            return Long.MAX_VALUE;
        }
        return ChronoUnit.DAYS.between(probe.measuredAt(), Instant.now());
    }

    /**
     * Etat du worker ML pour la supervision : joignabilite et version servie.
     *
     * @return etat agrege du modele
     */
    @Transactional(readOnly = true)
    public ModelStatusView modelStatus() {
        for (Predictor predictor : predictors) {
            if (predictor instanceof MlPredictor ml) {
                var health = ml.health();
                if (health.isEmpty()) {
                    return new ModelStatusView(false, null, 0, "FAO_FALLBACK",
                            "Worker ML injoignable : repli sur le bilan hydrique FAO-56");
                }
                var body = health.get();
                int featureCount = body.get("features") instanceof Number n ? n.intValue() : 0;
                return new ModelStatusView(true,
                        body.get("modelVersion") == null ? null
                                : String.valueOf(body.get("modelVersion")),
                        featureCount, "ML", "Worker ML operationnel");
            }
        }
        return new ModelStatusView(false, null, 0, "FAO_FALLBACK",
                "Aucun predicteur ML configure");
    }

    private Predictor selectPredictor(int horizonDays) {        return predictors.stream()
                .filter(p -> p instanceof MlPredictor)
                .filter(p -> p.supports(horizonDays))
                .findFirst()
                .or(() -> predictors.stream()
                        .filter(p -> !(p instanceof MlPredictor))
                        .filter(p -> p.supports(horizonDays))
                        .findFirst())
                .orElseThrow(() -> new DomainException("RECOMMANDATION_NO_PREDICTOR",
                        "Aucun predicteur disponible pour l'horizon " + horizonDays + " jours."));
    }

    private static List<String> inputTrace(ParcelSignals signals, DoseComputation computation) {
        return List.of(
                "parcelId=" + signals.parcelId(),
                "horizonDays=" + signals.horizonDays(),
                "rainSumMm=" + round2(signals.rainSumMm()),
                "et0SumMm=" + round2(signals.et0SumMm()),
                "sensorHumidity=" + signals.sensorHumidity(),
                "waterQuotaM3Ha=" + signals.waterQuotaM3Ha(),
                "rawDoseMm=" + computation.rawDoseMm(),
                "degradation=" + String.join(",", signals.degradation()));
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
