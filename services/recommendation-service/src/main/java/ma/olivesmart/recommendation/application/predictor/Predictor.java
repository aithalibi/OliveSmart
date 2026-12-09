package ma.olivesmart.recommendation.application.predictor;

import ma.olivesmart.recommendation.domain.ParcelSignals;

/**
 * Point d'extension du moteur de dose.
 *
 * <p>La premiere implementation est purement Java (bilan hydrique FAO-56). Un
 * modele entraine (LSTM, TCN, boosting residuel) sera branche derriere la meme
 * interface sans toucher au service applicatif : il suffira d'une nouvelle
 * implementation declaree en bean et d'un {@link #code()} distinct.</p>
 */
public interface Predictor {

    /** Identifiant stable du modele, expose dans le contrat REST (modelCode). */
    String code();

    /** Version du modele, exposee dans le contrat REST (modelVersion). */
    String version();

    /** Vrai si ce predicteur sert le mode et l'horizon demandes. */
    boolean supports(int horizonDays);

    /**
     * Dose brute en millimetres, avant garde-fous.
     *
     * @param signals signaux meteo, sonde et quota deja rassembles
     * @return dose brute sur l'horizon, en mm
     */
    double predictNetDoseMm(ParcelSignals signals);
}
