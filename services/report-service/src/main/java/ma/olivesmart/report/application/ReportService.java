package ma.olivesmart.report.application;

import ma.olivesmart.common.domain.irrigation.IrrigationConstants;
import ma.olivesmart.report.domain.AlertLogEntry;
import ma.olivesmart.report.domain.AlertLogQuery;
import ma.olivesmart.report.domain.IrrigationLogEntry;
import ma.olivesmart.report.domain.IrrigationLogQuery;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Requetes d'agregation du modele de lecture.
 *
 * <p>Aucune dependance externe : les totaux sont recalcules a partir des lignes
 * locales, ce qui garantit que le service reste disponible meme si les services
 * producteurs sont indisponibles.</p>
 */
@Service
@Transactional(readOnly = true)
public class ReportService {

    private final IrrigationLogQuery irrigationLogQuery;
    private final AlertLogQuery alertLogQuery;

    public ReportService(IrrigationLogQuery irrigationLogQuery, AlertLogQuery alertLogQuery) {
        this.irrigationLogQuery = irrigationLogQuery;
        this.alertLogQuery = alertLogQuery;
    }

    public ReportViews.WaterUse waterUse(UUID parcelId, Instant from, Instant to) {
        List<IrrigationLogEntry> entries = irrigationLogQuery.findForParcel(parcelId, from, to);
        Totals totals = Totals.of(entries);
        return new ReportViews.WaterUse(parcelId, from, to, totals.doseMm, totals.volumeM3Ha,
                totals.count, averageDailyMm(totals.doseMm, from, to));
    }

    public ReportViews.Compliance compliance(UUID parcelId, Instant from, Instant to) {
        List<IrrigationLogEntry> entries = irrigationLogQuery.findForParcel(parcelId, from, to);
        List<AlertLogEntry> alerts = alertLogQuery.findForParcel(parcelId, from, to);
        long acknowledged = alerts.stream().filter(a -> a.getAcknowledgedAt() != null).count();
        double rate = alerts.isEmpty() ? 0.0 : (double) acknowledged / alerts.size();
        return new ReportViews.Compliance(parcelId, from, to, entries.size(), alerts.size(), rate);
    }

    public ReportViews.Summary summary(Instant from, Instant to) {
        List<IrrigationLogEntry> entries = irrigationLogQuery.findBetween(from, to);
        Map<UUID, List<IrrigationLogEntry>> byParcel = new LinkedHashMap<>();
        for (IrrigationLogEntry entry : entries) {
            byParcel.computeIfAbsent(entry.getParcelId(), k -> new ArrayList<>()).add(entry);
        }
        List<ReportViews.ParcelSummary> parcels = new ArrayList<>();
        for (Map.Entry<UUID, List<IrrigationLogEntry>> group : byParcel.entrySet()) {
            Totals totals = Totals.of(group.getValue());
            parcels.add(new ReportViews.ParcelSummary(group.getKey(), totals.doseMm, totals.volumeM3Ha, totals.count));
        }
        parcels.sort(Comparator.comparingDouble(ReportViews.ParcelSummary::totalVolumeM3Ha).reversed());
        return new ReportViews.Summary(from, to, List.copyOf(parcels));
    }

    public List<IrrigationLogEntry> irrigationEntries(UUID parcelId, Instant from, Instant to) {
        return irrigationLogQuery.findForParcel(parcelId, from, to);
    }

    private static double averageDailyMm(double totalDoseMm, Instant from, Instant to) {
        long days = dayCount(from, to);
        if (days <= 0) {
            return 0.0;
        }
        return totalDoseMm / days;
    }

    private static long dayCount(Instant from, Instant to) {
        long seconds = Duration.between(from, to).getSeconds();
        if (seconds <= 0) {
            return 0L;
        }
        // Un intervalle inclusif : le jour de depart compte comme un jour.
        return (seconds / 86_400L) + 1L;
    }

    /** Resultat intermediaire d'une agregation sur un ensemble de lignes. */
    private record Totals(int count, double doseMm, double volumeM3Ha) {

        static Totals of(List<IrrigationLogEntry> entries) {
            if (entries.isEmpty()) {
                return new Totals(0, 0.0, 0.0);
            }
            double dose = 0.0;
            double volume = 0.0;
            for (IrrigationLogEntry entry : entries) {
                dose += entry.getDoseMm();
                volume += entry.getDoseMm() * IrrigationConstants.MM_TO_M3_PER_HA;
            }
            return new Totals(entries.size(), dose, volume);
        }
    }
}
