-- Modele de lecture du service de rapports : journal d'irrigation et journal d'alertes.
-- Ces tables sont des projections : elles sont reconstruites a partir des evenements.

CREATE TABLE irrigation_log (
    id                BIGSERIAL      PRIMARY KEY,
    parcel_id         UUID           NOT NULL,
    recommendation_id UUID           NOT NULL,
    issued_at         TIMESTAMPTZ    NOT NULL,
    horizon_days      INT            NOT NULL,
    dose_mm           DOUBLE PRECISION NOT NULL,
    dose_m3_ha        DOUBLE PRECISION NOT NULL,
    model_code        VARCHAR(40),
    model_version     VARCHAR(40),
    reliability       VARCHAR(20)
);

CREATE INDEX idx_irrigation_log_parcel_issued ON irrigation_log (parcel_id, issued_at);
CREATE UNIQUE INDEX idx_irrigation_log_recommendation ON irrigation_log (recommendation_id);

CREATE TABLE alert_log (
    id              BIGSERIAL   PRIMARY KEY,
    parcel_id       UUID        NOT NULL,
    alert_id        UUID        NOT NULL UNIQUE,
    severity        VARCHAR(16),
    code            VARCHAR(60),
    raised_at       TIMESTAMPTZ NOT NULL,
    acknowledged_at TIMESTAMPTZ
);

CREATE INDEX idx_alert_log_parcel_raised ON alert_log (parcel_id, raised_at);
