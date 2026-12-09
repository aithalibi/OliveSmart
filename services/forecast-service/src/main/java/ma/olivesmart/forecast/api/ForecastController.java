package ma.olivesmart.forecast.api;

import ma.olivesmart.forecast.application.ForecastService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/forecasts")
public class ForecastController {

    private final ForecastService forecastService;

    public ForecastController(ForecastService forecastService) {
        this.forecastService = forecastService;
    }

    @GetMapping("/parcels/{parcelId}")
    public ForecastDtos.ForecastView forecast(@PathVariable UUID parcelId,
                                              @RequestParam(defaultValue = "7") int horizonDays) {
        return forecastService.forecast(parcelId, LocalDate.now(), horizonDays);
    }

    @GetMapping("/parcels/{parcelId}/rain-sum")
    public ForecastDtos.RainSumView rainSum(@PathVariable UUID parcelId,
                                            @RequestParam(defaultValue = "7") int horizonDays) {
        return forecastService.rainSum(parcelId, LocalDate.now(), horizonDays);
    }
}
