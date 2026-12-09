package ma.olivesmart.report.application;

import ma.olivesmart.common.domain.irrigation.IrrigationConstants;
import ma.olivesmart.report.domain.AlertLogEntry;
import ma.olivesmart.report.domain.AlertLogQuery;
import ma.olivesmart.report.domain.IrrigationLogEntry;
import ma.olivesmart.report.domain.IrrigationLogQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Verifie l'arithmetique d'agregation sans Spring ni base de donnees. */
class ReportServiceTest {

    private static final UUID PARCEL = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID OTHER_PARCEL = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final LocalDate DAY = LocalDate.of(2025, 6, 1);

    private final List<IrrigationLogEntry> entries = new ArrayList<>();
    private final List<AlertLogEntry> alerts = new ArrayList<>();
    private ReportService service;

    @BeforeEach
    void setUp() {
        entries.clear();
        alerts.clear();
        service = new ReportService(new InMemoryIrrigationLogQuery(entries), new InMemoryAlertLogQuery(alerts));
    }

    @Test
    void waterUseSumsDosesAndConvertsToVolumePerHectare() {
        entry(PARCEL, 4.0, 0);
        entry(PARCEL, 6.0, 0);
        entry(PARCEL, 5.0, 0);

        ReportViews.WaterUse result = service.waterUse(PARCEL, day(0), day(6));

        assertThat(result.totalDoseMm()).isCloseTo(15.0, within(1e-9));
        double expectedVolume = (4.0 + 6.0 + 5.0) * IrrigationConstants.MM_TO_M3_PER_HA;
        assertThat(result.totalVolumeM3Ha()).isCloseTo(expectedVolume, within(1e-9));
        assertThat(result.daysCount()).isEqualTo(3);
        assertThat(result.averageDailyMm()).isCloseTo(15.0 / 7, within(1e-9));
    }

    @Test
    void waterUseReturnsZerosForEmptyRange() {
        ReportViews.WaterUse result = service.waterUse(PARCEL, day(0), day(9));

        assertThat(result.totalDoseMm()).isZero();
        assertThat(result.totalVolumeM3Ha()).isZero();
        assertThat(result.daysCount()).isZero();
        assertThat(result.averageDailyMm()).isZero();
        assertThat(result.averageDailyMm()).isFinite();
    }

    @Test
    void waterUseIgnoresEntriesOutsideParcelOrWindow() {
        entry(PARCEL, 4.0, 0);
        entry(OTHER_PARCEL, 10.0, 0);
        entry(PARCEL, 9.0, 40);

        ReportViews.WaterUse result = service.waterUse(PARCEL, day(0), day(6));

        assertThat(result.totalDoseMm()).isCloseTo(4.0, within(1e-9));
        assertThat(result.daysCount()).isEqualTo(1);
        assertThat(result.totalVolumeM3Ha()).isCloseTo(40.0, within(1e-9));
    }

    @Test
    void complianceCountsEntriesAndAcknowledgedAlerts() {
        entry(PARCEL, 3.0, 0);
        entry(PARCEL, 3.0, 1);
        alert(PARCEL, true, 0);
        alert(PARCEL, false, 1);
        alert(PARCEL, true, 2);
        alert(PARCEL, false, 3);

        ReportViews.Compliance result = service.compliance(PARCEL, day(0), day(6));

        assertThat(result.entries()).isEqualTo(2);
        assertThat(result.alerts()).isEqualTo(4);
        assertThat(result.acknowledgedRate()).isCloseTo(0.5, within(1e-9));
    }

    @Test
    void complianceReturnsZeroRateWhenNoAlerts() {
        ReportViews.Compliance result = service.compliance(PARCEL, day(0), day(6));

        assertThat(result.entries()).isZero();
        assertThat(result.alerts()).isZero();
        assertThat(result.acknowledgedRate()).isZero();
    }

    @Test
    void summaryAggregatesPerParcelOrderedByVolumeDescending() {
        entry(OTHER_PARCEL, 2.0, 0);
        entry(PARCEL, 5.0, 0);
        entry(PARCEL, 4.0, 1);
        entry(OTHER_PARCEL, 8.0, 1);

        ReportViews.Summary result = service.summary(day(0), day(6));

        assertThat(result.parcels()).hasSize(2);
        assertThat(result.parcels().get(0).parcelId()).isEqualTo(OTHER_PARCEL);
        assertThat(result.parcels().get(0).totalVolumeM3Ha()).isCloseTo(100.0, within(1e-9));
        assertThat(result.parcels().get(1).parcelId()).isEqualTo(PARCEL);
        assertThat(result.parcels().get(1).totalDoseMm()).isCloseTo(9.0, within(1e-9));
        assertThat(result.parcels().get(1).daysCount()).isEqualTo(2);
    }

    @Test
    void summaryIsEmptyWhenNothingInWindow() {
        entry(PARCEL, 5.0, 90);

        ReportViews.Summary result = service.summary(day(0), day(6));

        assertThat(result.parcels()).isEmpty();
    }

    private void entry(UUID parcelId, double doseMm, int dayOffset) {
        entries.add(new IrrigationLogEntry(parcelId, UUID.randomUUID(), day(dayOffset), 7,
                doseMm, doseMm * IrrigationConstants.MM_TO_M3_PER_HA, "OLV-3", "1.0", "HIGH"));
    }

    private void alert(UUID parcelId, boolean acknowledged, int dayOffset) {
        AlertLogEntry entry = new AlertLogEntry(parcelId, UUID.randomUUID(), "HIGH", "DOSE_CAP",
                day(dayOffset));
        if (acknowledged) {
            entry.acknowledge(day(dayOffset).plusSeconds(60));
        }
        alerts.add(entry);
    }

    private static Instant day(int offset) {
        return DAY.plusDays(offset).atStartOfDay().toInstant(ZoneOffset.UTC);
    }

    /** Port en memoire, filtre de la meme facon que la requete JPA. */
    private record InMemoryIrrigationLogQuery(List<IrrigationLogEntry> data) implements IrrigationLogQuery {

        @Override
        public List<IrrigationLogEntry> findForParcel(UUID parcelId, Instant from, Instant to) {
            return data.stream()
                    .filter(e -> e.getParcelId().equals(parcelId))
                    .filter(e -> !e.getIssuedAt().isBefore(from) && !e.getIssuedAt().isAfter(to))
                    .toList();
        }

        @Override
        public List<IrrigationLogEntry> findBetween(Instant from, Instant to) {
            return data.stream()
                    .filter(e -> !e.getIssuedAt().isBefore(from) && !e.getIssuedAt().isAfter(to))
                    .toList();
        }
    }

    private record InMemoryAlertLogQuery(List<AlertLogEntry> data) implements AlertLogQuery {

        @Override
        public List<AlertLogEntry> findForParcel(UUID parcelId, Instant from, Instant to) {
            return data.stream()
                    .filter(a -> a.getParcelId().equals(parcelId))
                    .filter(a -> !a.getRaisedAt().isBefore(from) && !a.getRaisedAt().isAfter(to))
                    .toList();
        }
    }
}
