package ma.olivesmart.irrigation.infrastructure;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ma.olivesmart.irrigation.config.IrrigationProperties;
import ma.olivesmart.irrigation.domain.DailyWeather;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Mono;

/**
 * Lecture des previsions aupres de forecast-service, avec repli climatologique.
 *
 * <p>Un echec amont n'interrompt jamais le calcul : la liste renvoyee est le
 * repli local et l'appelant marque la recommandation comme degradee.</p>
 */
@Component
public class HttpWeatherAdapter implements WeatherPort {

    private static final Logger log = LoggerFactory.getLogger(HttpWeatherAdapter.class);

    private final WebClient client;
    private final long timeoutMs;
    private final IrrigationProperties properties;

    public HttpWeatherAdapter(WebClient.Builder builder, IrrigationProperties properties) {
        this.client = builder.baseUrl(properties.getForecastBaseUrl()).build();
        this.timeoutMs = properties.getRequestTimeoutMs();
        this.properties = properties;
    }

    @Override
    public List<DailyWeather> fetch(UUID parcelId, LocalDate from, int horizonDays) {
        try {
            String body = ServiceHeaders.withServiceIdentity(
                            client.get().uri("/api/v1/forecasts/parcels/{id}?horizonDays={h}", parcelId, horizonDays),
                            properties)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofMillis(timeoutMs))
                    .onErrorResume(e -> Mono.empty())
                    .block();

            List<DailyWeather> parsed = parse(body);
            if (parsed.size() >= horizonDays) {
                return parsed;
            }
            log.warn("Previsions incompletes pour {} ({} jours), repli climatologique",
                    parcelId, parsed.size());
        } catch (RuntimeException e) {
            log.warn("forecast-service injoignable pour {} : {}", parcelId, e.toString());
        }
        return ClimatologicalWeatherFallback.generate(from, horizonDays);
    }

    private List<DailyWeather> parse(String body) {
        List<DailyWeather> result = new ArrayList<>();
        if (body == null || body.isBlank()) {
            return result;
        }
        try {
            JsonNode root = new ObjectMapper().readTree(body);
            JsonNode days = root.path("days");
            if (!days.isArray()) {
                return result;
            }
            for (JsonNode day : days) {
                LocalDate date = readDate(day);
                double et0 = day.path("et0Mm").asDouble(Double.NaN);
                double rain = day.path("rainMm").asDouble(0.0);
                if (date != null && Double.isFinite(et0)) {
                    result.add(new DailyWeather(date, et0, rain));
                }
            }
        } catch (Exception e) {
            log.warn("Reponse de prevision illisible : {}", e.toString());
        }
        return result;
    }

    private LocalDate readDate(JsonNode day) {
        for (String field : List.of("day", "date")) {
            String value = day.path(field).asText(null);
            if (value != null) {
                try {
                    return LocalDate.parse(value);
                } catch (DateTimeParseException ignored) {
                    // champ absent ou format inattendu : on tente le suivant
                }
            }
        }
        return null;
    }
}
