-- Battements de coeur des services et des instances du parc.
CREATE TABLE service_heartbeat (
    id           BIGSERIAL    PRIMARY KEY,
    service_name VARCHAR(60)  NOT NULL,
    instance_id  VARCHAR(120) NOT NULL,
    reported_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    status       VARCHAR(16)  NOT NULL,
    latency_ms   INTEGER,
    error_count  INTEGER
);

-- Lecture du dernier battement par service et fenetre de fraicheur.
CREATE INDEX idx_service_heartbeat_service_reported
    ON service_heartbeat (service_name, reported_at DESC);
