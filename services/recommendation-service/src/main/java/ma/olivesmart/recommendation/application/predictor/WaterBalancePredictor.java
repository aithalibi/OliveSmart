package ma.olivesmart.recommendation.application.predictor;

import ma.olivesmart.common.domain.agro.PenmanMonteith;
import ma.olivesmart.common.domain.irrigation.IrrigationConstants;
import ma.olivesmart.recommendation.domain.DailyWeather;
import ma.olivesmart.recommendation.domain.ParcelSignals;

import org.springframework.stereotype.Component;

/**
 * Predicteur de reference : bilan hydrique FAO-56 sur l'horizon demande.
 *
 * <p>Dose brute = somme des ETc de l'horizon - pluie efficace. Le coefficient
 * cultural vient de {@link PenmanMonteith#standardOliveKc(int)} et la pluie
 * efficace de {@link PenmanMonteith#operationalEffectiveRainfall(double)}, tous
 * deux alignes sur le notebook OLV-3.</p>
 *
 * <p>Le resultat est une dose BRUTE : les garde-fous (plafond de debit, pluie,
 * quota, dose negligeable) sont appliques ensuite par le service applicatif.</p>
 */
@Component
public class WaterBalancePredictor implements Predictor {

    static final String MODEL_CODE = "fao56-water-balance";
    static final String MODEL_VERSION = "1.0.0";

    @Override
    public String code() {
        return MODEL_CODE;
    }

    @Override
    public String version() {
        return MODEL_VERSION;
    }

    @Override
    public boolean supports(int horizonDays) {
        return IrrigationConstants.isSupportedHorizon(horizonDays);
    }

    @Override
    public double predictNetDoseMm(ParcelSignals signals) {
        double etcSum = 0.0;
        double effectiveRainSum = 0.0;
        for (DailyWeather day : signals.weather()) {
            double kc = PenmanMonteith.standardOliveKc(day.day().getDayOfYear());
            etcSum += PenmanMonteith.etc(kc, day.et0Mm());
            effectiveRainSum += PenmanMonteith.operationalEffectiveRainfall(day.rainMm());
        }
        double net = etcSum - effectiveRainSum;
        return net > 0 ? net : 0.0;
    }
}
