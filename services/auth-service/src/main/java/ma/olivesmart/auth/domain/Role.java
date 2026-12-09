package ma.olivesmart.auth.domain;

/** Roles applicatifs definis par le cahier des charges (T1.2). */
public enum Role {
    FARMER,
    AGRONOMIST,
    ADMIN,
    RESEARCHER,
    SERVICE;

    /** Convention Spring Security : les autorites sont prefixees par ROLE_. */
    public String authority() {
        return "ROLE_" + name();
    }
}
