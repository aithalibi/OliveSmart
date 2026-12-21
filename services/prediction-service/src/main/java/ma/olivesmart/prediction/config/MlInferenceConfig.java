package ma.olivesmart.prediction.config;

import com.fasterxml.jackson.databind.ObjectMapper;

import ma.olivesmart.prediction.application.Fao56DoseModel;
import ma.olivesmart.prediction.application.MlDoseModel;
import ma.olivesmart.prediction.application.MlInferenceClient;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Cable le worker d'inference Python dans la liste des moteurs du service. */
@Configuration(proxyBeanMethods = false)
public class MlInferenceConfig {

    @Bean
    public MlInferenceClient mlInferenceClient(MlInferenceProperties properties, ObjectMapper mapper) {
        return MlDoseModel.buildClient(properties.getBaseUrl(), properties.getServiceToken(),
                properties.getTimeout(), mapper);
    }

    @Bean
    public MlDoseModel mlDoseModel(MlInferenceClient client, Fao56DoseModel fallback,
                                   MlInferenceProperties properties) {
        return new MlDoseModel(client, fallback, properties.isEnabled());
    }
}
