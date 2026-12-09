package ma.olivesmart.recommendation.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Reglages du moteur de recommandation et des appels aux services amont. */
@ConfigurationProperties(prefix = "olivesmart.recommendation")
public class RecommendationProperties {

    private String modelCode = "fao56-water-balance";
    private String modelVersion = "1.0.0";
    private String weatherBaseUrl = "http://weather-service";
    private String forecastBaseUrl = "http://forecast-service";
    private String sensorBaseUrl = "http://sensor-service";
    private String parcelBaseUrl = "http://parcel-service";
    private int weatherMaxAgeHours = 48;
    private long requestTimeoutMs = 2500;
    private Double defaultQuotaM3Ha = 4500.0;

    public String getModelCode() {
        return modelCode;
    }

    public void setModelCode(String modelCode) {
        this.modelCode = modelCode;
    }

    public String getModelVersion() {
        return modelVersion;
    }

    public void setModelVersion(String modelVersion) {
        this.modelVersion = modelVersion;
    }

    public String getWeatherBaseUrl() {
        return weatherBaseUrl;
    }

    public void setWeatherBaseUrl(String weatherBaseUrl) {
        this.weatherBaseUrl = weatherBaseUrl;
    }

    public String getForecastBaseUrl() {
        return forecastBaseUrl;
    }

    public void setForecastBaseUrl(String forecastBaseUrl) {
        this.forecastBaseUrl = forecastBaseUrl;
    }

    public String getSensorBaseUrl() {
        return sensorBaseUrl;
    }

    public void setSensorBaseUrl(String sensorBaseUrl) {
        this.sensorBaseUrl = sensorBaseUrl;
    }

    public String getParcelBaseUrl() {
        return parcelBaseUrl;
    }

    public void setParcelBaseUrl(String parcelBaseUrl) {
        this.parcelBaseUrl = parcelBaseUrl;
    }

    public int getWeatherMaxAgeHours() {
        return weatherMaxAgeHours;
    }

    public void setWeatherMaxAgeHours(int weatherMaxAgeHours) {
        this.weatherMaxAgeHours = weatherMaxAgeHours;
    }

    public long getRequestTimeoutMs() {
        return requestTimeoutMs;
    }

    public void setRequestTimeoutMs(long requestTimeoutMs) {
        this.requestTimeoutMs = requestTimeoutMs;
    }

    public Double getDefaultQuotaM3Ha() {
        return defaultQuotaM3Ha;
    }

    public void setDefaultQuotaM3Ha(Double defaultQuotaM3Ha) {
        this.defaultQuotaM3Ha = defaultQuotaM3Ha;
    }
}
