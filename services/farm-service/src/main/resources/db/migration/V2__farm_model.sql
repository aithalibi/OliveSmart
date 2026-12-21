-- Modele farm : exploitation, parcelle (v2), profil agronomique, affectation.
-- Les lignes de la V1 sont conservees : une exploitation est creee par
-- proprietaire, puis chaque parcelle y est rattachee.

CREATE TABLE exploitation (
    id         UUID         PRIMARY KEY,
    name       VARCHAR(120) NOT NULL,
    owner_id   UUID         NOT NULL,
    region     VARCHAR(80),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_exploitation_owner ON exploitation (owner_id);

INSERT INTO exploitation (id, name, owner_id, region, created_at)
SELECT gen_random_uuid(),
       'Exploitation de ' || left(owner_id::text, 8),
       owner_id,
       NULL,
       MIN(created_at)
FROM parcel
GROUP BY owner_id;

ALTER TABLE parcel ADD COLUMN farm_id UUID;
ALTER TABLE parcel ADD COLUMN variety VARCHAR(30);
ALTER TABLE parcel ADD COLUMN latitude DOUBLE PRECISION;
ALTER TABLE parcel ADD COLUMN longitude DOUBLE PRECISION;
ALTER TABLE parcel ADD COLUMN altitude_m INTEGER;
ALTER TABLE parcel ADD COLUMN weather_zone_id UUID;

UPDATE parcel p SET farm_id = e.id
FROM exploitation e
WHERE e.owner_id = p.owner_id;

ALTER TABLE parcel ALTER COLUMN farm_id SET NOT NULL;
ALTER TABLE parcel
    ADD CONSTRAINT fk_parcel_farm FOREIGN KEY (farm_id) REFERENCES exploitation (id);
CREATE INDEX idx_parcel_farm_id ON parcel (farm_id);

CREATE TABLE agro_profile (
    id              UUID             PRIMARY KEY,
    parcel_id       UUID             NOT NULL,
    taw_mm          DOUBLE PRECISION NOT NULL,
    root_depth_mm   DOUBLE PRECISION NOT NULL,
    soil_texture    VARCHAR(30)      NOT NULL,
    raw_ratio       DOUBLE PRECISION NOT NULL DEFAULT 0.5,
    kc              DOUBLE PRECISION NOT NULL,
    canopy_index    DOUBLE PRECISION,
    d_star_mm       DOUBLE PRECISION NOT NULL DEFAULT 20.0,
    eta             DOUBLE PRECISION NOT NULL DEFAULT 0.9,
    updated_at      TIMESTAMPTZ      NOT NULL DEFAULT now(),
    CONSTRAINT fk_profile_parcel FOREIGN KEY (parcel_id) REFERENCES parcel (id),
    CONSTRAINT uq_profile_parcel UNIQUE (parcel_id),
    CONSTRAINT ck_profile_taw CHECK (taw_mm >= 65 AND taw_mm <= 110),
    CONSTRAINT ck_profile_kc CHECK (kc > 0 AND kc <= 1.3),
    CONSTRAINT ck_profile_eta CHECK (eta > 0 AND eta <= 1)
);

-- Reprise du profil historique porte par la parcelle : kc laisse a 1.0
-- (coefficient cultural neutre) tant que l'agronome ne l'a pas ajuste.
INSERT INTO agro_profile (id, parcel_id, taw_mm, root_depth_mm, soil_texture, kc)
SELECT gen_random_uuid(), id, taw_mm, root_depth_mm, soil_texture, 1.0
FROM parcel;

ALTER TABLE parcel DROP CONSTRAINT ck_parcel_taw;
ALTER TABLE parcel DROP COLUMN taw_mm;
ALTER TABLE parcel DROP COLUMN root_depth_mm;
ALTER TABLE parcel DROP COLUMN soil_texture;

CREATE TABLE assignment (
    id            UUID        PRIMARY KEY,
    parcel_id     UUID        NOT NULL,
    agronomist_id UUID        NOT NULL,
    starts_on     DATE        NOT NULL,
    ends_on       DATE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_assignment_parcel FOREIGN KEY (parcel_id) REFERENCES parcel (id),
    CONSTRAINT ck_assignment_range CHECK (ends_on IS NULL OR ends_on >= starts_on)
);

CREATE INDEX idx_assignment_parcel ON assignment (parcel_id, starts_on DESC);
CREATE INDEX idx_assignment_agronomist ON assignment (agronomist_id);
