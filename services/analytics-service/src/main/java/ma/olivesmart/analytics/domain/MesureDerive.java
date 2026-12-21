package ma.olivesmart.analytics.domain;

import java.util.List;

/**
 * Test de Kolmogorov-Smirnov a deux echantillons, utilise pour detecter une
 * derive de distribution des residus (BPMN 4, etape "derive KS").
 *
 * @param statistic   statistique D, dans [0 ; 1]
 * @param pValue      p-valeur asymptotique
 * @param sampleSize  effectif cumule des deux echantillons
 * @param significant vrai si la derive depasse le seuil configure
 */
public record MesureDerive(double statistic, double pValue, int sampleSize, boolean significant) {

    /**
     * Compare les residus de reference et les residus recents.
     *
     * @param reference residus de la fenetre de reference
     * @param recent    residus de la fenetre recente
     * @param threshold p-valeur sous laquelle la derive est significative
     * @return mesure de derive
     */
    public static MesureDerive of(List<Double> reference, List<Double> recent, double threshold) {
        if (reference == null || recent == null || reference.isEmpty() || recent.isEmpty()) {
            return new MesureDerive(0.0, 1.0, 0, false);
        }
        double[] a = reference.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        double[] b = recent.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        double d = twoSampleKs(a, b);
        int n = a.length + b.length;
        double pValue = asymptoticPValue(d, a.length, b.length);
        return new MesureDerive(round4(d), round4(pValue), n, pValue < threshold);
    }

    private static double twoSampleKs(double[] a, double[] b) {
        double statistic = 0.0;
        int i = 0;
        int j = 0;
        while (i < a.length && j < b.length) {
            double value = Math.min(a[i], b[j]);
            while (i < a.length && a[i] <= value) {
                i++;
            }
            while (j < b.length && b[j] <= value) {
                j++;
            }
            statistic = Math.max(statistic,
                    Math.abs((double) i / a.length - (double) j / b.length));
        }
        return statistic;
    }

    private static double asymptoticPValue(double d, int n1, int n2) {
        if (d <= 0) {
            return 1.0;
        }
        double effective = Math.sqrt((double) n1 * n2 / (n1 + n2));
        double lambda = (effective + 0.12 + 0.11 / effective) * d;
        double sum = 0.0;
        for (int k = 1; k <= 100; k++) {
            double term = 2 * Math.pow(-1, k - 1) * Math.exp(-2.0 * k * k * lambda * lambda);
            sum += term;
            if (Math.abs(term) < 1e-10) {
                break;
            }
        }
        return Math.min(1.0, Math.max(0.0, sum));
    }

    private static double round4(double value) {
        return Math.round(value * 10_000.0) / 10_000.0;
    }
}
