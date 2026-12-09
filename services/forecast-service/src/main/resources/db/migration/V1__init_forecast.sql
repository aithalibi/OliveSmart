-- Previsions journalieres par parcelle (TimescaleDB).
CREATE TABLE daily_forecast (
    id           BIGSERIAL    PRIMARY KEY,
    parcel_id    UUID         NOT NULL,
    day          DATE         NOT NULL,
    tmin_c       DOUBLE PRECISION NOT NULL,
    tmax_c       DOUBLE PRECISION NOT NULL,
    humidity_pct DOUBLE PRECISION NOT NULL,
    wind_ms      DOUBLE PRECISION NOT NULL,
    solar_mj     DOUBLE PRECISION NOT NULL,
    rain_mm      DOUBLE PRECISION NOT NULL,
    et0_mm       DOUBLE PRECISION NOT NULL,
    CONSTRAINT uq_daily_forecast_parcel_day UNIQUE (parcel_id, day)
);

-- Lecture par parcelle sur une fenetre de jours : index composite dedie.
CREATE INDEX idx_daily_forecast_parcel_day ON daily_forecast (parcel_id, day);
