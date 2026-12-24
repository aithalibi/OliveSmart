package ma.olivesmart.irrigation.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Reglages du moteur de recommandation et des appels aux services amont. */
@ConfigurationProperties(prefix = "olivesmart.irrigation")
public class IrrigationProperties {

    private String modelCode = "fao56-water-balance";
    private String modelVersion = "1.0.0";
    /** Le service de mesures et de previsions est fusionne dans farm-service. */
    private String forecastBaseUrl = "http://farm-service";
    private String sensorBaseUrl = "http://farm-service";
    private String parcelBaseUrl = "http://farm-service";
    private int weatherMaxAgeHours = 48;
    private long requestTimeoutMs = 2500;
    private Double defaultQuotaM3Ha = 4500.0;

    /** Worker d'inference Python OLV-3 ; vide desactive le predicteur ML. */
    private String predictionBaseUrl = "http://ml-inference-service:8097";
    /** Jeton de service attendu par le worker, vide si le worker n'en exige pas. */
    private String serviceToken = "";
    /** Delai maximal d'un appel d'inference, en millisecondes. */
    private long mlTimeoutMs = 2500;
    /** Horizon servi par le modele entraine. */
    private int mlHorizonDays = 7;
    /** Valeurs de repli du profil agronomique lorsque le service ferme ne repond pas. */
    private double profileTawMm = 85.0;
    private double profileRawRatio = 0.5;
    private double profileKc = 0.65;
    /** Identite de service presentee aux services internes. */
    private String serviceUserId = "irrigation-service";
    private String serviceRoles = "ROLE_SERVICE";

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

    public String getFarmBaseUrl() {
        return parcelBaseUrl;
    }

    public void setFarmBaseUrl(String parcelBaseUrl) {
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

    public String getPredictionBaseUrl() {
        return predictionBaseUrl;
    }

    public void setPredictionBaseUrl(String predictionBaseUrl) {
        this.predictionBaseUrl = predictionBaseUrl;
    }

    public String getServiceToken() {
        return serviceToken;
    }

    public void setServiceToken(String serviceToken) {
        this.serviceToken = serviceToken;
    }

    public long getMlTimeoutMs() {
        return mlTimeoutMs;
    }

    public void setMlTimeoutMs(long mlTimeoutMs) {
        this.mlTimeoutMs = mlTimeoutMs;
    }

    public int getMlHorizonDays() {        return mlHorizonDays;
    }

    public void setMlHorizonDays(int mlHorizonDays) {
        this.mlHorizonDays = mlHorizonDays;
    }

    public double getProfileTawMm() {
        return profileTawMm;
    }

    public void setProfileTawMm(double profileTawMm) {
        this.profileTawMm = profileTawMm;
    }

    public double getProfileRawRatio() {
        return profileRawRatio;
    }

    public void setProfileRawRatio(double profileRawRatio) {
        this.profileRawRatio = profileRawRatio;
    }

    public double getProfileKc() {
        return profileKc;
    }

    public void setProfileKc(double profileKc) {
        this.profileKc = profileKc;
    }

    public String getServiceUserId() {
        return serviceUserId;
    }

    public void setServiceUserId(String serviceUserId) {
        this.serviceUserId = serviceUserId;
    }

    public String getServiceRoles() {
        return serviceRoles;
    }

    public void setServiceRoles(String serviceRoles) {
        this.serviceRoles = serviceRoles;
    }
}
