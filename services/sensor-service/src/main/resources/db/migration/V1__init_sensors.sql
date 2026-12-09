-- Sondes d'humidite du sol et leurs releves.

CREATE TABLE sensor (
    id           UUID        PRIMARY KEY,
    parcel_id    UUID        NOT NULL,
    serial       VARCHAR(64) NOT NULL UNIQUE,
    type         VARCHAR(30) NOT NULL,
    depth_cm     INTEGER     NOT NULL,
    installed_at TIMESTAMPTZ NOT NULL,
    active       BOOLEAN     NOT NULL DEFAULT TRUE
);

CREATE INDEX idx_sensor_parcel ON sensor (parcel_id);

CREATE TABLE sensor_reading (
    id             BIGSERIAL        PRIMARY KEY,
    sensor_id      UUID             NOT NULL REFERENCES sensor (id) ON DELETE CASCADE,
    parcel_id      UUID             NOT NULL,
    measured_at    TIMESTAMPTZ      NOT NULL,
    humidity_pct   DOUBLE PRECISION NOT NULL,
    temperature_c  DOUBLE PRECISION
);

-- Requetes de series temporelles par sonde : l'ordre du couple est significatif.
CREATE INDEX idx_reading_sensor_measured ON sensor_reading (sensor_id, measured_at);
CREATE INDEX idx_reading_parcel_measured ON sensor_reading (parcel_id, measured_at);
