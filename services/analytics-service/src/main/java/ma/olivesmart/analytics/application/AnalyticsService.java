package ma.olivesmart.analytics.application;

import ma.olivesmart.analytics.api.AnalyticsDtos.AgroIndicatorView;
import ma.olivesmart.analytics.api.AnalyticsDtos.AlertView;
import ma.olivesmart.analytics.api.AnalyticsDtos.CampaignReportView;
import ma.olivesmart.analytics.api.AnalyticsDtos.CoveragePoint;
import ma.olivesmart.analytics.api.AnalyticsDtos.DriftView;
import ma.olivesmart.analytics.api.AnalyticsDtos.ObservationRequest;
import ma.olivesmart.analytics.api.AnalyticsDtos.ObservationView;
import ma.olivesmart.analytics.api.AnalyticsDtos.QualityView;
import ma.olivesmart.analytics.api.AnalyticsDtos.RecalibrationView;
import ma.olivesmart.analytics.config.AnalyticsProperties;
import ma.olivesmart.analytics.domain.AlerteQualite;
import ma.olivesmart.analytics.domain.IndicateurAgro;
import ma.olivesmart.analytics.domain.IndicateurQualite;
import ma.olivesmart.analytics.domain.MesureDerive;
import ma.olivesmart.analytics.domain.Observation;
import ma.olivesmart.analytics.domain.PaireObservation;
import ma.olivesmart.analytics.infrastructure.AlerteQualiteRepository;
import ma.olivesmart.analytics.infrastructure.ObservationRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Surveillance de la qualite du modele.
 *
 * <p>Le service reconstitue la cible a partir des observations, calcule RMSE,
 * biais et couverture, mesure la derive par test de Kolmogorov-Smirnov puis
 * leve une alerte et demande une recalibration hors seuil (BPMN 4).</p>
 */
@Service
@Transactional
public class AnalyticsService {

    private final ObservationRepository observations;
    private final AlerteQualiteRepository alerts;
    private final AnalyticsProperties properties;

    public AnalyticsService(ObservationRepository observations, AlerteQualiteRepository alerts,
                            AnalyticsProperties properties) {
        this.observations = observations;
        this.alerts = alerts;
        this.properties = properties;
    }

    /** Enregistre une observation dose appliquee / dose predite. */
    public ObservationView record(ObservationRequest request) {
        Observation observation = new Observation(UUID.randomUUID(), request.parcelId(),
                request.day(), request.observedMm(), request.predictedMm(),
                request.intervalLowMm(), request.intervalHighMm(), request.modelCode(),
                request.modelVersion());
        return ObservationView.of(observations.save(observation));
    }

    @Transactional(readOnly = true)
    public List<ObservationView> observations(LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(properties.getWindowDays() - 1L) : from;
        return observations.findByDayBetweenOrderByDayAsc(start, end).stream()
                .map(ObservationView::of)
                .toList();
    }

    /**
     * Indicateurs de qualite sur une fenetre.
     *
     * @param modelCode modele optionnel ; toutes les observations si null
     * @param from      debut de fenetre
     * @param to        fin de fenetre
     * @return qualite, avec la liste des seuils enfreints
     */
    @Transactional(readOnly = true)
    public QualityView quality(String modelCode, LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(properties.getWindowDays() - 1L) : from;
        List<PaireObservation> paires = observations.findByDayBetweenOrderByDayAsc(start, end).stream()
                .filter(o -> modelCode == null || modelCode.equalsIgnoreCase(o.getModeleCode()))
                .map(Observation::toPaire)
                .toList();
        IndicateurQualite metrics = IndicateurQualite.of(paires);
        return QualityView.of(modelCode, start, end, metrics, breachesOf(metrics));
    }

    /**
     * Courbe de couverture cumulee, un point par jour observe.
     *
     * @param modelCode modele optionnel
     * @param from      debut de fenetre
     * @param to        fin de fenetre
     * @return points ordonnes par date
     */
    @Transactional(readOnly = true)
    public List<CoveragePoint> coverageTimeSeries(String modelCode, LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(properties.getWindowDays() - 1L) : from;
        List<PaireObservation> all = observations.findByDayBetweenOrderByDayAsc(start, end).stream()
                .filter(o -> modelCode == null || modelCode.equalsIgnoreCase(o.getModeleCode()))
                .map(Observation::toPaire)
                .toList();

        List<CoveragePoint> points = new ArrayList<>();
        List<PaireObservation> cumul = new ArrayList<>();
        for (PaireObservation p : all) {
            cumul.add(p);
            IndicateurQualite q = IndicateurQualite.of(cumul);
            points.add(new CoveragePoint(p.day(), q.coveragePct(), q.meanWidthMm(), q.sampleSize()));
        }
        return points;
    }

    /**
     * Mesure de derive entre observations de reference et observations recentes.
     *
     * @param modelCode modele optionnel
     * @param from      debut de la fenetre recente
     * @param to        fin de la fenetre recente
     * @return mesure KS et indicateur de degradation
     */
    @Transactional(readOnly = true)
    public DriftView drift(String modelCode, LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(properties.getWindowDays() - 1L) : from;
        List<Double> reference = observations.findByReferenceTrueOrderByDayAsc().stream()
                .filter(o -> modelCode == null || modelCode.equalsIgnoreCase(o.getModeleCode()))
                .map(Observation::residualMm)
                .toList();
        List<Double> recent = observations.findByDayBetweenOrderByDayAsc(start, end).stream()
                .filter(o -> modelCode == null || modelCode.equalsIgnoreCase(o.getModeleCode()))
                .map(Observation::residualMm)
                .toList();
        MesureDerive measure = MesureDerive.of(reference, recent,
                properties.getDriftPValueThreshold());
        return new DriftView(modelCode, start, end, measure, measure.significant());
    }

    @Transactional(readOnly = true)
    public List<AlertView> alerts(boolean onlyOpen) {
        List<AlerteQualite> found = onlyOpen
                ? alerts.findByResolueLeIsNullOrderByLeveeLeDesc()
                : alerts.findAllByOrderByLeveeLeDesc();
        return found.stream().map(AlertView::of).toList();
    }

    /** Cloture une alerte apres correction. */
    public AlertView resolve(UUID alertId) {
        AlerteQualite alerte = alerts.findById(alertId)
                .orElseThrow(() -> new ma.olivesmart.common.domain.exception.DomainException(
                        "ALERTE_INCONNUE", "Alerte inconnue : " + alertId));
        alerte.resoudre();
        return AlertView.of(alerts.save(alerte));
    }

    /**
     * Evalue la qualite et leve les alertes correspondantes.
     *
     * @param modelCode modele surveille
     * @param modelVersion version servie
     * @param from      debut de fenetre
     * @param to        fin de fenetre
     * @return alertes creees, vide si la qualite est conforme
     */
    public List<AlertView> evaluate(String modelCode, String modelVersion, LocalDate from,
                                    LocalDate to) {
        QualityView quality = quality(modelCode, from, to);
        List<AlertView> created = new ArrayList<>();
        for (String breach : quality.breaches()) {
            double value = switch (breach) {
                case "RMSE" -> quality.metrics().rmseMm();
                case "COUVERTURE" -> quality.metrics().coveragePct();
                default -> quality.metrics().biasMm();
            };
            double threshold = switch (breach) {
                case "RMSE" -> properties.getRmseThresholdMm();
                case "COUVERTURE" -> properties.getCoverageThresholdPct();
                default -> properties.getBiasThresholdMm();
            };
            created.add(AlertView.of(alerts.save(new AlerteQualite(UUID.randomUUID(), modelCode,
                    modelVersion, breach, value, threshold, messageFor(breach, value, threshold)))));
        }
        return created;
    }

    /**
     * Prepare la demande de recalibration a envoyer au service de prediction.
     *
     * @param modelCode    modele a recalibrer
     * @param modelVersion version servie
     * @param reason       motif
     * @return demande datee
     */
    @Transactional(readOnly = true)
    public RecalibrationView recalibration(String modelCode, String modelVersion, String reason) {
        return new RecalibrationView(modelCode, modelVersion,
                reason == null || reason.isBlank() ? "DERIVE_QUALITE" : reason,
                properties.getWindowDays(), Instant.now());
    }

    /**
     * Indicateurs agronomiques d'une campagne.
     *
     * @param campaignYear annee ; annee courante si null
     * @return volumes prescrits, appliques et economises
     */
    @Transactional(readOnly = true)
    public AgroIndicatorView agroIndicators(Integer campaignYear) {
        int year = campaignYear == null ? LocalDate.now().getYear() : campaignYear;
        LocalDate from = LocalDate.of(year, 1, 1);
        LocalDate to = LocalDate.of(year, 12, 31);
        List<Observation> found = observations.findByDayBetweenOrderByDayAsc(from, to);

        double predicted = found.stream().mapToDouble(Observation::getPredictedMm).sum();
        double applied = found.stream().mapToDouble(Observation::getObservedMm).sum();
        double avgDose = found.isEmpty() ? 0.0 : applied / found.size();
        long followed = found.stream().filter(o -> Math.abs(o.residualMm()) <= 2.0).count();
        double coverage = found.isEmpty() ? 0.0 : followed * 100.0 / found.size();

        IndicateurAgro indicator = new IndicateurAgro(year, round2(predicted), round2(applied),
                round2(Math.max(0.0, predicted - applied)), found.size(), round2(avgDose),
                round2(coverage));
        return AgroIndicatorView.of(indicator);
    }

    /**
     * Rapport de campagne agregeant qualite, pire alerte et indicateurs agro.
     *
     * @param campaignYear annee de campagne
     * @return rapport
     */
    @Transactional(readOnly = true)
    public CampaignReportView campaignReport(Integer campaignYear) {
        int year = campaignYear == null ? LocalDate.now().getYear() : campaignYear;
        LocalDate from = LocalDate.of(year, 1, 1);
        LocalDate to = LocalDate.of(year, 12, 31);
        QualityView quality = quality(null, from, to);
        AlertView worst = alerts(false).stream()
                .max(Comparator.comparingDouble(a -> Math.abs(a.value() - a.threshold())))
                .map(AlertView.class::cast)
                .orElse(null);
        return new CampaignReportView(year, quality.metrics(), worst, agroIndicators(year));
    }

    private List<String> breachesOf(IndicateurQualite metrics) {
        List<String> breaches = new ArrayList<>();
        if (metrics.sampleSize() < properties.getMinSampleSize()) {
            return breaches;
        }
        if (metrics.rmseMm() > properties.getRmseThresholdMm()) {
            breaches.add("RMSE");
        }
        if (metrics.coveragePct() < properties.getCoverageThresholdPct()) {
            breaches.add("COUVERTURE");
        }
        if (Math.abs(metrics.biasMm()) > properties.getBiasThresholdMm()) {
            breaches.add("BIAIS");
        }
        return breaches;
    }

    private static String messageFor(String breach, double value, double threshold) {
        return String.format("Seuil %s depasse : %.2f (seuil %.2f)", breach, value, threshold);
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
