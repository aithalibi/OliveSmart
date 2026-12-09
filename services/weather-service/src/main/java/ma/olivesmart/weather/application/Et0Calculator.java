package ma.olivesmart.weather.application;

import ma.olivesmart.common.domain.agro.PenmanMonteith;
import ma.olivesmart.weather.domain.DailyWeather;
import org.springframework.stereotype.Component;

/**
 * Traduit une observation journaliere en indicateurs agronomiques.
 *
 * <p>Aucune formule FAO-56 n'est reimplementee ici : la classe s'appuie
 * exclusivement sur {@link PenmanMonteith}, reference unique et partagee
 * publiee par common-domain. Les parametres editoriaux (altitude, latitude)
 * viennent de la station ; le jour de l'annee est deduit de la date.</p>
 */
@Component
public class Et0Calculator {

    /**
     * Calcule ET0, Kc, ETc et la pluie efficace pour le jour de l'observation.
     *
     * @param weather    synthese meteo du jour
     * @param latitude   latitude de la station (degres decimaux)
     * @param elevationM altitude de la station (m)
     * @return les indicateurs calcules
     */
    public Et0Result compute(DailyWeather weather, double latitude, double elevationM) {
        int doy = weather.day().getDayOfYear();

        double et0 = PenmanMonteith.et0(
                weather.tmeanC(),
                weather.tmaxC(),
                weather.tminC(),
                weather.humidityPct(),
                weather.windMs(),
                weather.solarMj(),
                doy,
                latitude,
                elevationM);
        double kc = PenmanMonteith.standardOliveKc(doy);
        double etc = PenmanMonteith.etc(kc, et0);
        double effectiveRain = PenmanMonteith.effectiveRainfall(weather.rainfallMm());

        return new Et0Result(weather.day(), et0, kc, etc, effectiveRain);
    }
}
