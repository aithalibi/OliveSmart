package ma.olivesmart.prediction.application;

import ma.olivesmart.common.domain.exception.DomainException;
import ma.olivesmart.prediction.api.PredictionDtos;
import ma.olivesmart.prediction.api.PredictionDtos.CalibrationRequest;
import ma.olivesmart.prediction.api.PredictionDtos.CalibrationView;
import ma.olivesmart.prediction.api.PredictionDtos.InferenceStatusView;
import ma.olivesmart.prediction.api.PredictionDtos.ModelVersionView;
import ma.olivesmart.prediction.api.PredictionDtos.ModelView;
import ma.olivesmart.prediction.api.PredictionDtos.PredictionRequest;
import ma.olivesmart.prediction.api.PredictionDtos.PredictionView;
import ma.olivesmart.prediction.api.PredictionDtos.VersionRequest;
import ma.olivesmart.prediction.config.PredictionProperties;
import ma.olivesmart.prediction.domain.CalibrationConforme;
import ma.olivesmart.prediction.domain.DoseBounds;
import ma.olivesmart.prediction.domain.Modele;
import ma.olivesmart.prediction.domain.Prediction;
import ma.olivesmart.prediction.domain.StatutVersion;
import ma.olivesmart.prediction.domain.VersionModele;
import ma.olivesmart.prediction.infrastructure.CalibrationRepository;
import ma.olivesmart.prediction.infrastructure.ModeleRepository;
import ma.olivesmart.prediction.infrastructure.PredictionRepository;
import ma.olivesmart.prediction.infrastructure.VersionModeleRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Prediction de dose et gestion du cycle de vie des modeles.
 *
 * <p>La dose est bornee par {@link DoseBounds#capMm(int)} puis encadree par le
 * quantile de calibration conforme de la version servie.</p>
 */
@Service
@Transactional
public class PredictionService {

    private static final Logger LOG = LoggerFactory.getLogger(PredictionService.class);

    private static final int[] HORIZONS = {3, 7, 14};
    private static final int DEFAULT_HORIZON = 7;
    private static final double DEFAULT_LEVEL = 0.90;

    private final ModeleRepository modeles;
    private final VersionModeleRepository versions;
    private final CalibrationRepository calibrations;
    private final PredictionRepository predictions;
    private final List<DoseModel> engines;
    private final PredictionProperties properties;

    public PredictionService(ModeleRepository modeles, VersionModeleRepository versions,
                             CalibrationRepository calibrations, PredictionRepository predictions,
                             List<DoseModel> engines, PredictionProperties properties) {
        this.modeles = modeles;
        this.versions = versions;
        this.calibrations = calibrations;
        this.predictions = predictions;
        this.engines = List.copyOf(engines);
        this.properties = properties;
    }

    /**
     * Produit une prediction pour une parcelle.
     *
     * @param request     signaux d'entree
     * @param correlationId identifiant de correlation, facultatif
     * @return prediction persistee
     */
    public PredictionView predict(PredictionRequest request, String correlationId) {
        int horizon = request.horizonDays() == null ? DEFAULT_HORIZON : request.horizonDays();
        if (!isSupportedHorizon(horizon)) {
            throw new DomainException("PREDICTION_HORIZON_INVALIDE",
                    "horizonDays doit valoir 3, 7 ou 14.");
        }

        DoseModel.FeatureVector vector = new DoseModel.FeatureVector(horizon, request.et0SumMm(),
                request.etcSumMm(), request.rainMm(), request.sensorHumidityPct(),
                request.probeAgeDays(), request.soilMoisturePct(), request.tawMm(),
                request.rawRatio(), request.kc(), toWeather(request.weather()));

        Modele modele = resolveModel(request.modelCode());
        VersionModele version = resolveVersion(modele);
        DoseModel engine = resolveEngine(modele);
        boolean degraded = vector.degraded() || Fao56DoseModel.FAMILLE.equals(modele.getFamille());

        if (engine instanceof MlDoseModel ml) {
            var detailed = ml.predictDetailed(request.parcelId().toString(), vector);
            if (detailed.isPresent()) {
                var prediction = detailed.get();
                boolean mlDegraded = !"OK".equalsIgnoreCase(prediction.status());
                DoseBounds.Interval interval = DoseBounds.clamp(prediction.rawModelDoseMm(),
                        Math.max(0.0, prediction.highMm() - prediction.rawModelDoseMm()), horizon);
                Prediction saved = predictions.save(new Prediction(UUID.randomUUID(),
                        request.parcelId(), modele.getCode(), prediction.modelVersion(),
                        round2(interval.doseMm()), round2(prediction.lowMm()),
                        round2(prediction.highMm()), "CONFORMAL_GLISSANT",
                        interval.doseMm() == 0.0, vector.fingerprint()));
                return PredictionView.of(saved, horizon, mlDegraded);
            }
            LOG.debug("Worker ML indisponible : repli sur le bilan FAO-56 local");
            degraded = true;
        }

        double raw = engine.predict(vector);
        double quantile = calibrations
                .findFirstByModeleCodeAndVersionOrderByFenetreFinDesc(modele.getCode(), version.getVersion())
                .map(CalibrationConforme::getQuantileMm)
                .orElse(properties.getCoverageTarget() * raw);
        DoseBounds.Interval bounded = DoseBounds.clamp(raw, quantile, horizon);

        Prediction prediction = new Prediction(UUID.randomUUID(), request.parcelId(),
                modele.getCode(), version.getVersion(), round2(bounded.doseMm()),
                round2(bounded.lowMm()), round2(bounded.highMm()),
                degraded ? "CONFORMAL_DEGRADE" : "CONFORMAL_GLISSANT",
                bounded.doseMm() == 0.0, vector.fingerprint());
        Prediction saved = predictions.save(prediction);
        return PredictionView.of(saved, horizon, degraded);
    }

    @Transactional(readOnly = true)
    public List<PredictionView> predictions(UUID parcelId) {
        List<Prediction> found = parcelId == null
                ? predictions.findTop100ByOrderByProduiteLeDesc()
                : predictions.findByParcelIdOrderByProduiteLeDesc(parcelId);
        return found.stream()
                .map(p -> PredictionView.of(p, DEFAULT_HORIZON, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ModelView> models() {
        return modeles.findAllByOrderByCodeAsc().stream().map(ModelView::of).toList();
    }

    @Transactional(readOnly = true)
    public List<ModelVersionView> versions(String code) {
        Modele modele = requireModel(code);
        return versions.findByModeleIdOrderByCreeLeDesc(modele.getId()).stream()
                .map(ModelVersionView::of)
                .toList();
    }

    /** Enregistre une nouvelle version candidate pour un modele. */
    public ModelVersionView registerVersion(String code, VersionRequest request) {
        Modele modele = requireModel(code);
        if (versions.findByModeleIdAndVersion(modele.getId(), request.version()).isPresent()) {
            throw new DomainException("VERSION_DEJA_PRESENTE",
                    "La version " + request.version() + " existe deja pour " + code);
        }
        VersionModele version = new VersionModele(UUID.randomUUID(), modele.getId(),
                request.version(), request.mlflowRunId(), request.simulationSeed(),
                request.trainingSeed(), request.seasonalRmseMm(), request.seasonalCoveragePct());
        return ModelVersionView.of(versions.save(version));
    }

    /**
     * Promeut une version en production et archive la precedente.
     *
     * @param code    code du modele
     * @param version version a promouvoir
     * @return version promue
     */
    public ModelVersionView promote(String code, String version) {
        Modele modele = requireModel(code);
        VersionModele target = requireVersion(modele, version);
        Instant now = Instant.now();
        versions.findFirstByModeleIdAndStatutOrderByPublieLeDesc(modele.getId(), StatutVersion.PROMUE)
                .filter(current -> !current.getId().equals(target.getId()))
                .ifPresent(current -> current.archiver(now));
        target.promouvoir(now);
        return ModelVersionView.of(versions.save(target));
    }

    public ModelVersionView archive(String code, String version) {
        Modele modele = requireModel(code);
        VersionModele target = requireVersion(modele, version);
        if (target.getStatut() == StatutVersion.PROMUE) {
            throw new DomainException("VERSION_EN_PRODUCTION",
                    "Archiver d'abord une autre version promue.");
        }
        target.archiver(Instant.now());
        return ModelVersionView.of(versions.save(target));
    }

    @Transactional(readOnly = true)
    public List<CalibrationView> calibrations(String modelCode) {        List<CalibrationConforme> found = modelCode == null
                ? calibrations.findAll()
                : calibrations.findByModeleCodeOrderByFenetreFinDesc(modelCode);
        return found.stream().map(CalibrationView::of).toList();
    }

    /**
     * Enregistre une calibration conforme a partir des residus observes.
     *
     * @param request residus et fenetre
     * @return calibration enregistree
     */
    public CalibrationView calibrate(CalibrationRequest request) {
        double level = request.level() == null ? DEFAULT_LEVEL : request.level();
        double quantile = DoseBounds.quantile(request.residualsMm(), level);
        LocalDate end = request.windowEnd() == null ? LocalDate.now().minusDays(1) : request.windowEnd();
        LocalDate start = request.windowStart() == null
                ? end.minusDays(properties.getDefaultWindowDays() - 1L)
                : request.windowStart();
        if (start.isAfter(end)) {
            throw new DomainException("CALIBRATION_FENETRE_INVALIDE",
                    "La fenetre de calibration est inversee.");
        }

        List<Double> residuals = request.residualsMm();
        double observedCoverage = observedCoverage(residuals, quantile);
        CalibrationConforme calibration = new CalibrationConforme(UUID.randomUUID(),
                request.modelCode(), request.version(), "CONFORMAL_GLISSANT", level,
                round2(quantile), start, end, residuals.size(), observedCoverage);
        return CalibrationView.of(calibrations.save(calibration));
    }

    /** Part des residus couverts par le quantile retenu (%). */
    private static double observedCoverage(List<Double> residuals, double quantile) {
        if (residuals.isEmpty()) {
            return 0.0;
        }
        long covered = residuals.stream().filter(r -> r <= quantile).count();
        return Math.round(covered * 10_000.0 / residuals.size()) / 100.0;
    }

    /**
     * Etat du worker d'inference Python, pour la supervision.
     *
     * @return disponibilite et metadonnees du modele servi
     */
    @Transactional(readOnly = true)
    public InferenceStatusView inferenceStatus() {
        MlDoseModel engine = engines.stream()
                .filter(MlDoseModel.class::isInstance)
                .map(MlDoseModel.class::cast)
                .findFirst()
                .orElse(null);
        if (engine == null) {
            return new InferenceStatusView(false, false, null, null, 0, null, null, null,
                    "Moteur ML non cable");
        }
        return engine.status();
    }

    private Modele resolveModel(String code) {        String target = code == null || code.isBlank() ? properties.getDefaultModelCode() : code;
        return modeles.findByCode(target)
                .orElseThrow(() -> new DomainException("MODELE_INCONNU", "Modele inconnu : " + target));
    }

    private VersionModele resolveVersion(Modele modele) {
        return versions.findFirstByModeleIdAndStatutOrderByPublieLeDesc(modele.getId(), StatutVersion.PROMUE)
                .orElseThrow(() -> new DomainException("MODELE_SANS_VERSION",
                        "Aucune version promue pour " + modele.getCode()));
    }

    private DoseModel resolveEngine(Modele modele) {
        return engines.stream()
                .filter(e -> e.famille().equalsIgnoreCase(modele.getFamille()))
                .findFirst()
                .orElseGet(() -> engines.stream()
                        .filter(e -> Fao56DoseModel.FAMILLE.equals(e.famille()))
                        .findFirst()
                        .orElseThrow(() -> new DomainException("MODELE_SANS_MOTEUR",
                                "Aucun moteur pour la famille " + modele.getFamille())));
    }

    private Modele requireModel(String code) {
        return modeles.findByCode(code)
                .orElseThrow(() -> new DomainException("MODELE_INCONNU", "Modele inconnu : " + code));
    }

    private VersionModele requireVersion(Modele modele, String version) {
        return versions.findByModeleIdAndVersion(modele.getId(), version)
                .orElseThrow(() -> new DomainException("VERSION_INCONNUE",
                        "Version inconnue : " + version));
    }

    private static boolean isSupportedHorizon(int horizon) {
        for (int h : HORIZONS) {
            if (h == horizon) {
                return true;
            }
        }
        return false;
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    /** Projette la meteo recue sur le record du moteur ; null si absente. */
    private static DoseModel.Weather toWeather(PredictionDtos.WeatherRequest w) {
        if (w == null) {
            return null;
        }
        return new DoseModel.Weather(w.tmeanC(), w.tmaxC(), w.tminC(), w.rhPct(), w.u2Ms(),
                w.rsMjM2(), w.rain7Mm(), w.rain14Mm(), w.rain30Mm(), w.dryDays());
    }
}
