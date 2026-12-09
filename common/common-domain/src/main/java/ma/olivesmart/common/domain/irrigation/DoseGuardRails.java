package ma.olivesmart.common.domain.irrigation;

import java.util.ArrayList;
import java.util.List;

/**
 * Garde-fous de dose, portage fidele de {@code apply_business_rules} du notebook OLV-3.
 *
 * <p>L'ORDRE des regles est significatif et doit rester : plafond de debit, puis pluie prevue,
 * puis quota d'eau, puis dose negligeable. Inverser les etapes changerait le resultat.</p>
 */
public final class DoseGuardRails {

    private DoseGuardRails() {
    }

    /**
     * Applique les garde-fous a une dose brute issue du modele.
     *
     * @param rawDoseMm dose predite par le modele, avant toute regle
     * @param horizonDays horizon de la recommandation (jours)
     * @param ctx contexte metier (quota, pluie prevue, plafond systeme)
     * @return dose finale et drapeaux declenches
     */
    public static DoseOutcome apply(double rawDoseMm, int horizonDays, BusinessContext ctx) {
        if (horizonDays <= 0) {
            throw new IllegalArgumentException("horizonDays doit etre strictement positif");
        }
        List<DoseRuleFlag> flags = new ArrayList<>();
        double dose = sanitize(rawDoseMm);

        // 1. Plafond de debit du systeme d'irrigation.
        double cap = ctx.maxMmPerDay() * horizonDays;
        if (dose > cap) {
            dose = cap;
            flags.add(DoseRuleFlag.PLAFOND_DEBIT_SYSTEME);
        }

        // 2. Pluie prevue significative : la dose est divisee par deux.
        if (ctx.rainForecastMm() >= ctx.rainSkipMm()) {
            dose *= 0.5;
            flags.add(DoseRuleFlag.PLUIE_PREVUE_DOSE_REDUITE);
        }

        // 3. Quota d'eau de la parcelle, exprime en m3/ha.
        if (ctx.waterQuotaM3Ha() != null && dose * IrrigationConstants.MM_TO_M3_PER_HA > ctx.waterQuotaM3Ha()) {
            dose = ctx.waterQuotaM3Ha() / IrrigationConstants.MM_TO_M3_PER_HA;
            flags.add(DoseRuleFlag.QUOTA_EAU_ATTEINT);
        }

        // 4. Dose trop faible : on ne declenche pas d'irrigation.
        if (dose < ctx.minDoseMm()) {
            dose = 0.0;
            flags.add(DoseRuleFlag.DOSE_NEGLIGEABLE);
        }

        return new DoseOutcome(round1(dose), flags);
    }

    /** Borne la dose dans [0, 9 x horizon] sans appliquer les autres regles. */
    public static double clipToHorizon(double doseMm, int horizonDays) {
        double max = IrrigationConstants.MAX_MM_PER_DAY * horizonDays;
        return round1(Math.min(Math.max(sanitize(doseMm), 0.0), max));
    }

    private static double sanitize(double value) {
        return Double.isFinite(value) ? Math.max(value, 0.0) : 0.0;
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
