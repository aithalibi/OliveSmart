-- Observations dose predite / dose appliquee et alertes de qualite.
-- Le service reconstitue la cible, calcule RMSE, biais, couverture et derive KS
-- (BPMN 4) puis leve une alerte et demande une recalibration hors seuil.

CREATE TABLE observation (
    id               UUID PRIMARY KEY,
    parcel_id        UUID NOT NULL,
    day              DATE NOT NULL,
    observed_mm      DOUBLE PRECISION NOT NULL,
    predicted_mm     DOUBLE PRECISION NOT NULL,
    interval_low_mm  DOUBLE PRECISION NOT NULL,
    interval_high_mm DOUBLE PRECISION NOT NULL,
    model_code       VARCHAR(64) NOT NULL,
    model_version    VARCHAR(32) NOT NULL,
    reference        BOOLEAN NOT NULL DEFAULT FALSE,
    recorded_at      TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_observation_day ON observation (day DESC);
CREATE INDEX idx_observation_parcel ON observation (parcel_id, day DESC);
CREATE INDEX idx_observation_reference ON observation (reference, day DESC);

CREATE TABLE alerte_qualite (
    id             UUID PRIMARY KEY,
    modele_code    VARCHAR(64) NOT NULL,
    modele_version VARCHAR(32),
    metrique       VARCHAR(32) NOT NULL,
    valeur         DOUBLE PRECISION NOT NULL,
    seuil          DOUBLE PRECISION NOT NULL,
    message        VARCHAR(500) NOT NULL,
    elevee_le      TIMESTAMPTZ NOT NULL,
    resolue_le     TIMESTAMPTZ
);

CREATE INDEX idx_alerte_qualite_ouverte ON alerte_qualite (resolue_le, elevee_le DESC);
