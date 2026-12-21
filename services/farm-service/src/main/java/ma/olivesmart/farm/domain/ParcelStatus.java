package ma.olivesmart.farm.domain;

/** Cycle de vie d'une parcelle : les parcelles ne sont jamais supprimees physiquement. */
public enum ParcelStatus {
    ACTIVE,
    ARCHIVED
}
