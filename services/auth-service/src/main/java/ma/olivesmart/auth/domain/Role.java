package ma.olivesmart.auth.domain;

/**
 * Roles applicatifs definis par le cahier des charges (T1.2).
 *
 * <p>Les libelles reprennent exactement les acteurs des diagrammes de cas
 * d'usage : {@code EXPLOITANT}, {@code AGRONOME}, {@code ADMIN},
 * {@code PLANIFICATEUR} (declenche les campagnes) et {@code ML_ENGINEER}
 * (supervise la qualite des modeles). {@code SERVICE} est reserve aux appels
 * machine a machine, il n'est jamais attribue a un compte humain.</p>
 */
public enum Role {
    EXPLOITANT,
    AGRONOME,
    ADMIN,
    PLANIFICATEUR,
    ML_ENGINEER,
    SERVICE;

    /** Convention Spring Security : les autorites sont prefixees par ROLE_. */
    public String authority() {
        return "ROLE_" + name();
    }
}
