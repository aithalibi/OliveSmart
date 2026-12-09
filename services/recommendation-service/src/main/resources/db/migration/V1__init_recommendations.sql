CREATE TABLE recommendation (
    id               uuid PRIMARY KEY,
    parcel_id        uuid            NOT NULL,
    horizon_days     integer         NOT NULL,
    dose_mm          double precision NOT NULL,
    raw_dose_mm      double precision NOT NULL,
    dose_m3_ha       double precision NOT NULL,
    interval_low_mm  double precision NOT NULL,
    interval_high_mm double precision NOT NULL,
    rain_sum_mm      double precision NOT NULL,
    et0_sum_mm       double precision NOT NULL,
    model_code       varchar(40)     NOT NULL,
    model_version    varchar(40)     NOT NULL,
    mode             varchar(20)     NOT NULL,
    reliability      varchar(20)     NOT NULL,
    degraded         boolean         NOT NULL,
    degraded_reason  varchar(200),
    issued_at        timestamptz     NOT NULL,
    CONSTRAINT recommendation_horizon_check CHECK (horizon_days IN (3, 7, 14)),
    CONSTRAINT recommendation_reliability_check CHECK (reliability IN ('NOMINAL', 'DEGRADED'))
);

CREATE INDEX recommendation_parcel_issued_idx ON recommendation (parcel_id, issued_at DESC);

CREATE TABLE recommendation_flag (
    recommendation_id uuid        NOT NULL REFERENCES recommendation (id) ON DELETE CASCADE,
    position          integer     NOT NULL,
    flag              varchar(60) NOT NULL,
    PRIMARY KEY (recommendation_id, position)
);
