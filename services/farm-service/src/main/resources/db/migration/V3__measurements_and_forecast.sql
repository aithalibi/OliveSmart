-- Mesures terrain et previsions, absorbees depuis les anciens services
-- weather / sensor / forecast du MVP. Une seule base pour les parcelles et
-- les signaux simplifies le parcours de demonstration.
--
-- weather_observation : releves meteorologiques quotidiens (station ou
--   parcelle). Aucune table de reference n'existe dans le MVP.
-- sensor              : sonde d'humidite rattachee a une parcelle.
-- sensor_reading      : releves d'une sonde.
-- daily_forecast      : previsions journalieres par parcelle, marquees
--   "estimated" quand elles proviennent du generateur climatologique.

CREATE TABLE weather_observation (
    id           BIGSERIAL        PRIMARY KEY,
    station_id   VARCHAR(40)      NOT NULL,
    parcel_id    UUID             REFERENCES parcel (id),
    day          DATE             NOT NULL,
    tmean_c      DOUBLE PRECISION,
    tmax_c       DOUBLE PRECISION,
    tmin_c       DOUBLE PRECISION,
    humidity_pct DOUBLE PRECISION,
    wind_ms      DOUBLE PRECISION,
    solar_mj     DOUBLE PRECISION,
    rainfall_mm  DOUBLE PRECISION NOT NULL DEFAULT 0,
    et0_mm       DOUBLE PRECISION,
    source       VARCHAR(20)      NOT NULL DEFAULT 'OBSERVED',
    created_at   TIMESTAMPTZ      NOT NULL DEFAULT now(),
    CONSTRAINT ck_weather_source CHECK (source IN ('OBSERVED', 'ESTIMATED', 'MANUAL'))
);

CREATE UNIQUE INDEX uq_weather_station_day ON weather_observation (station_id, day);
CREATE INDEX idx_weather_parcel_day ON weather_observation (parcel_id, day);

CREATE TABLE sensor (
    id           UUID        PRIMARY KEY,
    parcel_id    UUID        NOT NULL REFERENCES parcel (id),
    serial       VARCHAR(64) NOT NULL UNIQUE,
    type         VARCHAR(30) NOT NULL,
    depth_cm     INTEGER     NOT NULL,
    installed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    active       BOOLEAN     NOT NULL DEFAULT TRUE
);

CREATE INDEX idx_sensor_parcel ON sensor (parcel_id);

CREATE TABLE sensor_reading (
    id            BIGSERIAL        PRIMARY KEY,
    sensor_id     UUID             NOT NULL REFERENCES sensor (id) ON DELETE CASCADE,
    parcel_id     UUID             NOT NULL REFERENCES parcel (id),
    measured_at   TIMESTAMPTZ      NOT NULL,
    humidity_pct  DOUBLE PRECISION NOT NULL,
    temperature_c DOUBLE PRECISION
);

CREATE INDEX idx_reading_sensor_measured ON sensor_reading (sensor_id, measured_at);
CREATE INDEX idx_reading_parcel_measured ON sensor_reading (parcel_id, measured_at);

CREATE TABLE daily_forecast (
    id           BIGSERIAL        PRIMARY KEY,
    parcel_id    UUID             NOT NULL REFERENCES parcel (id) ON DELETE CASCADE,
    day          DATE             NOT NULL,
    tmin_c       DOUBLE PRECISION NOT NULL,
    tmax_c       DOUBLE PRECISION NOT NULL,
    humidity_pct DOUBLE PRECISION NOT NULL,
    wind_ms      DOUBLE PRECISION NOT NULL,
    solar_mj     DOUBLE PRECISION NOT NULL,
    rain_mm      DOUBLE PRECISION NOT NULL,
    et0_mm       DOUBLE PRECISION NOT NULL,
    source       VARCHAR(20)      NOT NULL DEFAULT 'OBSERVED',
    CONSTRAINT uq_daily_forecast_parcel_day UNIQUE (parcel_id, day),
    CONSTRAINT ck_forecast_source CHECK (source IN ('OBSERVED', 'ESTIMATED'))
);

CREATE INDEX idx_daily_forecast_parcel_day ON daily_forecast (parcel_id, day);
