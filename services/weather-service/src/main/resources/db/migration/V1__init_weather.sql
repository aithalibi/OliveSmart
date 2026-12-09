-- Observations meteo journalieres par station.
--
-- La conversion en hypertable TimescaleDB (partitionnement par "day") est une
-- operation d'exploitation : elle exige de connaitre la politique de retention
-- et ne doit donc pas etre realisee par Flyway. L'index btree sur "day" reste
-- utile pour les requetes de plage avant comme apres conversion.
CREATE TABLE weather_observation (
    id           BIGSERIAL    PRIMARY KEY,
    station_id   VARCHAR(40)  NOT NULL,
    day          DATE         NOT NULL,
    tmean_c      DOUBLE PRECISION NOT NULL,
    tmax_c       DOUBLE PRECISION NOT NULL,
    tmin_c       DOUBLE PRECISION NOT NULL,
    humidity_pct DOUBLE PRECISION NOT NULL,
    wind_ms      DOUBLE PRECISION NOT NULL,
    solar_mj     DOUBLE PRECISION NOT NULL,
    rainfall_mm  DOUBLE PRECISION NOT NULL,
    lat          DOUBLE PRECISION NOT NULL,
    lon          DOUBLE PRECISION NOT NULL,
    elevation_m  DOUBLE PRECISION NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Une seule observation par station et par jour.
CREATE UNIQUE INDEX uq_weather_station_day ON weather_observation (station_id, day);

-- Acces par plage de dates, toutes stations confondues.
CREATE INDEX idx_weather_observation_day ON weather_observation (day);
