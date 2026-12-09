-- Parcelles : geometrie stockee en WKT (pas de dependance hibernate-spatial).
CREATE TABLE parcel (
    id            UUID             PRIMARY KEY,
    owner_id      UUID             NOT NULL,
    name          VARCHAR(120)     NOT NULL,
    area_ha       DOUBLE PRECISION NOT NULL,
    soil_texture  VARCHAR(30)      NOT NULL,
    taw_mm        DOUBLE PRECISION NOT NULL,
    root_depth_mm DOUBLE PRECISION NOT NULL,
    boundary_wkt  TEXT,
    status        VARCHAR(20)      NOT NULL DEFAULT 'ACTIVE',
    created_at    TIMESTAMPTZ      NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ      NOT NULL DEFAULT now(),
    CONSTRAINT ck_parcel_status CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    CONSTRAINT ck_parcel_taw CHECK (taw_mm >= 65 AND taw_mm <= 110)
);

CREATE INDEX idx_parcel_owner_id ON parcel (owner_id);
