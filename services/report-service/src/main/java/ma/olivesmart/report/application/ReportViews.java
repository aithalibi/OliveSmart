package ma.olivesmart.report.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Contrats de sortie des rapports agreges. */
public final class ReportViews {

    private ReportViews() {
    }

    public record WaterUse(
            UUID parcelId,
            Instant from,
            Instant to,
            double totalDoseMm,
            double totalVolumeM3Ha,
            int daysCount,
            double averageDailyMm
    ) {
    }

    public record Compliance(
            UUID parcelId,
            Instant from,
            Instant to,
            int entries,
            int alerts,
            double acknowledgedRate
    ) {
    }

    public record ParcelSummary(
            UUID parcelId,
            double totalDoseMm,
            double totalVolumeM3Ha,
            int daysCount
    ) {
    }

    public record Summary(
            Instant from,
            Instant to,
            List<ParcelSummary> parcels
    ) {
    }
}
