package ma.olivesmart.prediction.application;

import ma.olivesmart.common.domain.agro.PenmanMonteith;

import org.springframework.stereotype.Component;

/**
 * Repli physique : bilan hydrique FAO-56.
 *
 * <p>Utilise lorsque aucun modele entraine n'est disponible ou que la sonde est
 * perimee. La dose brute vaut {@code sum(ETc) - pluie efficace}, avec le
 * coefficient cultural standard de l'olivier.</p>
 */
@Component
public class Fao56DoseModel implements DoseModel {

    public static final String FAMILLE = "PHYSIQUE";

    @Override
    public String famille() {
        return FAMILLE;
    }

    @Override
    public double predict(FeatureVector inputs) {
        double effectiveRain = PenmanMonteith.operationalEffectiveRainfall(inputs.rainMm());
        double net = inputs.etcSumMm() - effectiveRain;
        return net > 0 ? net : 0.0;
    }
}
