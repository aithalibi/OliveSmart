-- Provenance de la prediction : tracabilite de la source (modele ML ou repli FAO-56).
ALTER TABLE recommandation
    ADD COLUMN prediction_source VARCHAR(30) NOT NULL DEFAULT 'FAO_FALLBACK',
    ADD COLUMN fallback_reason   VARCHAR(200),
    ADD COLUMN input_measured_at TIMESTAMPTZ;

ALTER TABLE recommandation
    ADD CONSTRAINT recommandation_prediction_source_ck
        CHECK (prediction_source IN ('ML', 'FAO_FALLBACK'));