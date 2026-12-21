package ma.olivesmart.prediction.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Reglages du service de prediction. */
@ConfigurationProperties(prefix = "olivesmart.prediction")
public class PredictionProperties {

    private String defaultModelCode = "hybrid-h7";
    private int defaultWindowDays = 365;
    private double coverageTarget = 0.90;

    public String getDefaultModelCode() {
        return defaultModelCode;
    }

    public void setDefaultModelCode(String defaultModelCode) {
        this.defaultModelCode = defaultModelCode;
    }

    public int getDefaultWindowDays() {
        return defaultWindowDays;
    }

    public void setDefaultWindowDays(int defaultWindowDays) {
        this.defaultWindowDays = defaultWindowDays;
    }

    public double getCoverageTarget() {
        return coverageTarget;
    }

    public void setCoverageTarget(double coverageTarget) {
        this.coverageTarget = coverageTarget;
    }
}
