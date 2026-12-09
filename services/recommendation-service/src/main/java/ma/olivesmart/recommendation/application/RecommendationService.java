package ma.olivesmart.recommendation.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import ma.olivesmart.common.domain.exception.DomainException;
import ma.olivesmart.common.domain.irrigation.DegradedReason;
import ma.olivesmart.common.domain.irrigation.IrrigationConstants;
import ma.olivesmart.common.domain.irrigation.RecommendationMode;
import ma.olivesmart.common.domain.irrigation.Reliability;
import ma.olivesmart.recommendation.api.RecommendationDtos.RecommendationResponse;
import ma.olivesmart.recommendation.application.predictor.Predictor;
import ma.olivesmart.recommendation.config.RecommendationProperties;
import ma.olivesmart.recommendation.domain.DoseComputation;
import ma.olivesmart.recommendation.domain.ParcelSignals;
import ma.olivesmart.recommendation.domain.Recommendation;
import ma.olivesmart.recommendation.infrastructure.ParcelPort;
import ma.olivesmart.recommendation.infrastructure.ParcelSnapshot;
import ma.olivesmart.recommendation.infrastructure.RecommendationRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestration d'une demande de recommandation.
 *
 * <p>Enchainement : validation de l'horizon, collecte des signaux, choix du
 * predicteur, calcul de la dose et des garde-fous, persistance, publication.</p>
 */
@Service
public class RecommendationService {

    private final SignalCollector signalCollector;
    private final DoseCalculator doseCalculator;
    private final RecommendationRepository repository;
    private final RecommendationEventPublisher publisher;
    private final ParcelPort parcelPort;
    private final List<Predictor> predictors;
    private final RecommendationProperties properties;

    public RecommendationService(SignalCollector signalCollector,
                                 DoseCalculator doseCalculator,
                                 RecommendationRepository repository,
                                 RecommendationEventPublisher publisher,
                                 ParcelPort parcelPort,
                                 List<Predictor> predictors,
                                 RecommendationProperties properties) {
        this.signalCollector = signalCollector;
        this.doseCalculator = doseCalculator;
        this.repository = repository;
        this.publisher = publisher;
        this.parcelPort = parcelPort;
        this.predictors = List.copyOf(predictors);
        this.properties = properties;
    }

    /**
     * Emet une recommandation de dose.
     *
     * @param parcelId      parcelle ciblee
     * @param horizonDays   horizon demande ; 7 si null
     * @param mode          mode d'inference ; PRECISION si null
     * @param correlationId identifiant de correlation de la requete
     * @return recommandation persistee
     */
    @Transactional
    public RecommendationResponse recommend(UUID parcelId, Integer horizonDays,
                                            RecommendationMode mode, String correlationId) {
        if (parcelId == null) {
            throw new DomainException("RECOMMENDATION_PARCEL_REQUIRED",
                    "Le champ parcelId est obligatoire.");
        }
        int horizon = horizonDays == null ? IrrigationConstants.DEFAULT_HORIZON : horizonDays;
        if (!IrrigationConstants.isSupportedHorizon(horizon)) {
            throw new DomainException("RECOMMENDATION_BAD_HORIZON",
                    "horizonDays doit valoir 3, 7 ou 14.");
        }
        RecommendationMode effectiveMode = mode == null ? RecommendationMode.PRECISION : mode;

        ensureParcelExists(parcelId);

        Instant now = Instant.now();
        ParcelSignals signals = signalCollector.collect(parcelId, horizon, now);
        Predictor predictor = selectPredictor(horizon);
        DoseComputation computation = doseCalculator.compute(signals, predictor);

        Reliability reliability = signals.isDegraded() ? Reliability.DEGRADED : Reliability.NOMINAL;
        Recommendation entity = new Recommendation(
                UUID.randomUUID(),
                parcelId,
                horizon,
                computation.doseMm(),
                computation.rawDoseMm(),
                computation.intervalLow(),
                computation.intervalHigh(),
                round2(signals.rainSumMm()),
                round2(signals.et0SumMm()),
                predictor.code(),
                predictor.version(),
                effectiveMode,
                reliability,
                signals.isDegraded(),
                degradedReason(signals),
                now,
                computation.flags());

        Recommendation saved = repository.save(entity);
        publisher.recommendationIssued(saved, correlationId);
        publisher.doseCapped(saved, correlationId);
        return toResponse(saved);
    }

    /**
     * Historique des recommandations d'une parcelle.
     *
     * @param parcelId parcelle concernee
     * @param pageable pagination
     * @return page de recommandations
     */
    @Transactional(readOnly = true)
    public Page<RecommendationResponse> history(UUID parcelId, Pageable pageable) {
        return repository.findByParcelIdOrderByIssuedAtDesc(parcelId, pageable).map(this::toResponse);
    }

    /**
     * Detail d'une recommandation.
     *
     * @param id identifiant
     * @return recommandation
     * @throws DomainException si introuvable
     */
    @Transactional(readOnly = true)
    public RecommendationResponse findById(UUID id) {
        return repository.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new DomainException("RECOMMENDATION_NOT_FOUND",
                        "Recommandation introuvable : " + id));
    }

    private void ensureParcelExists(UUID parcelId) {
        ParcelSnapshot snapshot = parcelPort.fetch(parcelId);
        if (snapshot != null && snapshot.known() && !snapshot.exists()) {
            throw new DomainException("RECOMMENDATION_PARCEL_NOT_FOUND",
                    "Parcelle inconnue : " + parcelId);
        }
        // Un instantane "inconnu" signifie que parcel-service n'a pas repondu :
        // on degrade plutot que de refuser la demande.
    }

    private Predictor selectPredictor(int horizonDays) {
        return predictors.stream()
                .filter(p -> p.supports(horizonDays))
                .findFirst()
                .orElseThrow(() -> new DomainException("RECOMMENDATION_NO_PREDICTOR",
                        "Aucun predicteur disponible pour l'horizon " + horizonDays + " jours."));
    }

    private static String degradedReason(ParcelSignals signals) {
        if (!signals.isDegraded()) {
            return null;
        }
        return String.join(",", signals.degradation());
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private RecommendationResponse toResponse(Recommendation r) {
        return new RecommendationResponse(
                r.getId(),
                r.getParcelId(),
                r.getHorizonDays(),
                r.getDoseMm(),
                r.getDoseM3Ha(),
                r.getIntervalLowMm(),
                r.getIntervalHighMm(),
                r.getModelCode(),
                r.getModelVersion(),
                r.getMode(),
                r.getReliability().name(),
                r.isDegraded(),
                r.getDegradedReason(),
                r.getFlags(),
                r.getRainSumMm(),
                r.getEt0SumMm(),
                r.getIssuedAt());
    }

    /** Raisons de degradation utilisees par le service, exposees pour les tests. */
    static List<String> knownReasons() {
        return List.of(DegradedReason.values()).stream().map(Enum::name).toList();
    }
}
