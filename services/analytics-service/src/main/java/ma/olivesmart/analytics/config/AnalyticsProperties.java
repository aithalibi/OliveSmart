package ma.olivesmart.analytics.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Seuils de qualite et de derive du modele. */
@ConfigurationProperties(prefix = "olivesmart.analytics")
public class AnalyticsProperties {

    private double rmseThresholdMm = 9.0;
    private double coverageThresholdPct = 80.0;
    private double biasThresholdMm = 3.0;
    private double driftPValueThreshold = 0.01;
    private int minSampleSize = 30;
    private int windowDays = 30;

    public double getRmseThresholdMm() {
        return rmseThresholdMm;
    }

    public void setRmseThresholdMm(double rmseThresholdMm) {
        this.rmseThresholdMm = rmseThresholdMm;
    }

    public double getCoverageThresholdPct() {
        return coverageThresholdPct;
    }

    public void setCoverageThresholdPct(double coverageThresholdPct) {
        this.coverageThresholdPct = coverageThresholdPct;
    }

    public double getBiasThresholdMm() {
        return biasThresholdMm;
    }

    public void setBiasThresholdMm(double biasThresholdMm) {
        this.biasThresholdMm = biasThresholdMm;
    }

    public double getDriftPValueThreshold() {
        return driftPValueThreshold;
    }

    public void setDriftPValueThreshold(double driftPValueThreshold) {
        this.driftPValueThreshold = driftPValueThreshold;
    }

    public int getMinSampleSize() {
        return minSampleSize;
    }

    public void setMinSampleSize(int minSampleSize) {
        this.minSampleSize = minSampleSize;
    }

    public int getWindowDays() {
        return windowDays;
    }

    public void setWindowDays(int windowDays) {
        this.windowDays = windowDays;
    }
}
