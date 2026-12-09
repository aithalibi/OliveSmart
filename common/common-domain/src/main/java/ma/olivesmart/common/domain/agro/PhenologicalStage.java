package ma.olivesmart.common.domain.agro;

/** Stade phenologique de l'olivier, pilote le coefficient cultural Kc. */
public enum PhenologicalStage {
    REPOS_HIVERNAL(0.65),
    DEBOURREMENT(0.65),
    FLORAISON(0.70),
    NOUAISON(0.70),
    GROSSISSEMENT_DU_FRUIT(0.70),
    MATURATION(0.70),
    RECOLTE(0.65);

    private final double defaultKc;

    PhenologicalStage(double defaultKc) {
        this.defaultKc = defaultKc;
    }

    public double defaultKc() {
        return defaultKc;
    }
}
