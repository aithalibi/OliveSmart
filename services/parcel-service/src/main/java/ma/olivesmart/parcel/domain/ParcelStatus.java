package ma.olivesmart.parcel.domain;

/** Cycle de vie d'une parcelle : les parcelles ne sont jamais supprimees physiquement. */
public enum ParcelStatus {
    ACTIVE,
    ARCHIVED
}
