-- Alertes agronomiques et techniques rattachees aux parcelles.
CREATE TABLE alert (
    id              UUID         PRIMARY KEY,
    parcel_id       UUID         NOT NULL,
    severity        VARCHAR(16)  NOT NULL,
    code            VARCHAR(60)  NOT NULL,
    message         VARCHAR(500) NOT NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'OPEN',
    raised_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    acknowledged_at TIMESTAMPTZ,
    acknowledged_by UUID,
    CONSTRAINT ck_alert_severity CHECK (severity IN ('INFO', 'WARNING', 'CRITICAL')),
    CONSTRAINT ck_alert_status CHECK (status IN ('OPEN', 'ACKNOWLEDGED'))
);

-- Recherche des alertes ouvertes d'une parcelle et historique chronologique.
CREATE INDEX idx_alert_parcel_status ON alert (parcel_id, status);
CREATE INDEX idx_alert_raised_at ON alert (raised_at);
