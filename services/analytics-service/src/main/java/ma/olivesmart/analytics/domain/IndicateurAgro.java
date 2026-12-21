package ma.olivesmart.analytics.domain;

/**
 * Indicateur agronomique de campagne.
 *
 * @param campaignYear        annee de campagne
 * @param originalVolumeM3    volume prescrit cumule (m3)
 * @param appliedVolumeM3     volume reellement applique (m3)
 * @param savedVolumeM3       economie realisee face a l'irrigation a la demande
 * @param irrigationsCount    nombre d'irrigations
 * @param avgDoseMm           dose moyenne appliquee (mm)
 * @param coveragePct         taux de suivi des recommandations (%)
 */
public record IndicateurAgro(
        int campaignYear,
        double originalVolumeM3,
        double appliedVolumeM3,
        double savedVolumeM3,
        long irrigationsCount,
        double avgDoseMm,
        double coveragePct) {
}
