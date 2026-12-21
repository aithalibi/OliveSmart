package ma.olivesmart.prediction.config;

import com.fasterxml.jackson.databind.ObjectMapper;

import ma.olivesmart.prediction.application.Fao56DoseModel;
import ma.olivesmart.prediction.application.MlDoseModel;
import ma.olivesmart.prediction.application.MlInferenceClient;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Reglages du worker d'inference Python qui sert les artefacts OLV-3.
 *
 * <p>Le worker est optionnel : s'il est desactive ou injoignable, la prediction
 * retombe sur le bilan FAO-56 local.</p>
 */
@ConfigurationProperties(prefix = "olivesmart.ml")
public class MlInferenceProperties {

    private boolean enabled = true;
    private String baseUrl = "http://localhost:8097";
    private String serviceToken = "";
    private Duration timeout = Duration.ofMillis(900);

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getServiceToken() {
        return serviceToken;
    }

    public void setServiceToken(String serviceToken) {
        this.serviceToken = serviceToken;
    }

    public Duration getTimeout() {
        return timeout;
    }

    public void setTimeout(Duration timeout) {
        this.timeout = timeout;
    }
}
