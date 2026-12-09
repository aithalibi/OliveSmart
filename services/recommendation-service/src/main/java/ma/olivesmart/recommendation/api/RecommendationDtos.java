package ma.olivesmart.recommendation.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;

import ma.olivesmart.common.domain.irrigation.RecommendationMode;

/**
 * Contrats REST du service de recommandation.
 *
 * <p>Les champs exposes correspondent exactement au contrat du PDF
 * (doseMm, doseM3Ha, intervalLowMm, intervalHighMm, modelCode, modelVersion,
 * reliability, degraded, degradedReason, issuedAt).</p>
 */
public final class RecommendationDtos {

    private RecommendationDtos() {
    }

    /**
     * Demande de recommandation.
     *
     * @param parcelId    parcelle ciblee, obligatoire
     * @param horizonDays horizon en jours : 3, 7 ou 14 ; 7 par defaut
     * @param mode        mode d'inference ; PRECISION par defaut
     */
    public record RecommendationRequest(
            @NotNull UUID parcelId,
            Integer horizonDays,
            RecommendationMode mode) {
    }

    /**
     * Recommandation retournee au client.
     *
     * @param id             identifiant de la recommandation
     * @param parcelId       parcelle concernee
     * @param horizonDays    horizon applique
     * @param doseMm         dose nette a appliquer sur l'horizon (mm)
     * @param doseM3Ha       volume correspondant (m3/ha)
     * @param intervalLowMm  borne basse de l'intervalle (mm)
     * @param intervalHighMm borne haute de l'intervalle (mm)
     * @param modelCode      modele utilise
     * @param modelVersion   version du modele
     * @param mode           mode d'inference retenu
     * @param reliability    NOMINAL ou DEGRADED
     * @param degraded       raccourci booleen de reliability
     * @param degradedReason causes de degradation, separees par des virgules
     * @param flags          garde-fous appliques, dans l'ordre
     * @param rainSumMm      pluie prevue sur l'horizon
     * @param et0SumMm       ET0 prevue sur l'horizon
     * @param issuedAt       horodatage d'emission
     */
    public record RecommendationResponse(
            UUID id,
            UUID parcelId,
            int horizonDays,
            double doseMm,
            double doseM3Ha,
            double intervalLowMm,
            double intervalHighMm,
            String modelCode,
            String modelVersion,
            RecommendationMode mode,
            String reliability,
            boolean degraded,
            String degradedReason,
            List<String> flags,
            double rainSumMm,
            double et0SumMm,
            Instant issuedAt) {
    }
}
