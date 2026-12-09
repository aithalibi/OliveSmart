package ma.olivesmart.report.api;

import ma.olivesmart.report.application.ReportService;
import ma.olivesmart.report.application.ReportViews;
import ma.olivesmart.report.domain.IrrigationLogEntry;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/** Requetes de reporting et export CSV du modele de lecture. */
@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    /** Fenetre maximale acceptee pour une requete, en jours. */
    static final long MAX_RANGE_DAYS = 366L;

    private static final long MAX_RANGE_DAYS = 366L;

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/water-use")
    public ReportViews.WaterUse waterUse(
            @RequestParam String parcelId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        Window window = Window.of(from, to);
        return reportService.waterUse(parseParcelId(parcelId), window.from(), window.to());
    }

    @GetMapping("/compliance")
    public ReportViews.Compliance compliance(
            @RequestParam String parcelId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        Window window = Window.of(from, to);
        return reportService.compliance(parseParcelId(parcelId), window.from(), window.to());
    }

    @GetMapping("/summary")
    public ReportViews.Summary summary(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        Window window = Window.of(from, to);
        return reportService.summary(window.from(), window.to());
    }

    @GetMapping(value = "/irrigation-log.csv", produces = "text/csv")
    public ResponseEntity<byte[]> irrigationLogCsv(
            @RequestParam String parcelId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        Window window = Window.of(from, to);
        StringBuilder csv = new StringBuilder(
                "parcelId,issuedAt,horizonDays,doseMm,doseM3Ha,modelCode,modelVersion,reliability\n");
        for (IrrigationLogEntry entry : reportService.irrigationEntries(parseParcelId(parcelId),
                window.from(), window.to())) {
            csv.append(entry.getParcelId()).append(',')
                    .append(DateTimeFormatter.ISO_INSTANT.format(entry.getIssuedAt())).append(',')
                    .append(entry.getHorizonDays()).append(',')
                    .append(entry.getDoseMm()).append(',')
                    .append(entry.getDoseM3Ha()).append(',')
                    .append(escape(entry.getModelCode())).append(',')
                    .append(escape(entry.getModelVersion())).append(',')
                    .append(escape(entry.getReliability())).append('\n');
        }
        String fileName = "irrigation-log-" + from + "-" + to + ".csv";
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static UUID parseParcelId(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Identifiant de parcelle invalide : " + value);
        }
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        if (value.indexOf(',') < 0 && value.indexOf('"') < 0 && value.indexOf('\n') < 0) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }

    /** Intervalle valide, exprime en instants UTC (bornes incluses). */
    private record Window(Instant from, Instant to) {

        static Window of(LocalDate from, LocalDate to) {
            if (from.isAfter(to)) {
                throw new IllegalArgumentException("La date de debut depasse la date de fin");
            }
            long days = Duration.between(from.atStartOfDay(), to.atStartOfDay()).toDays();
            if (days > MAX_RANGE_DAYS) {
                throw new IllegalArgumentException("La plage demandee depasse " + MAX_RANGE_DAYS + " jours");
            }
            return new Window(from.atStartOfDay().toInstant(ZoneOffset.UTC),
                    to.atTime(23, 59, 59, 999_000_000).toInstant(ZoneOffset.UTC));
        }
    }
}
