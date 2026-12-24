package ma.olivesmart.irrigation.config;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

import ma.olivesmart.irrigation.application.predictor.MlPredictor;

/**
 * Branchement du predicteur adosse au worker Python OLV-3.
 *
 * <p>Le bean n'est declare que si {@code olivesmart.irrigation.prediction-base-url}
 * est renseigne : sans cette URL la plateforme reste sur le bilan hydrique
 * FAO-56 et aucune degradation n'est signalee.</p>
 */
@Configuration(proxyBeanMethods = false)
public class MlPredictorConfig {

    @Bean
    public MlPredictor mlPredictor(WebClient.Builder builder, IrrigationProperties properties,
                                   ObjectMapper mapper) {
        return new MlPredictor(builder, properties, mapper);
    }
}