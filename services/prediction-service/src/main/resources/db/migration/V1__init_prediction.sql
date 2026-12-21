-- Modele de prevision, versions, calibration conforme et predictions.
-- Les quantiles de calibration sont ceux du rapport de recherche : fenetre
-- glissante de 365 jours, couverture observee 89,7 %, largeur moyenne 18,7 mm.

CREATE TABLE modele (
    id              UUID PRIMARY KEY,
    code            VARCHAR(64)  NOT NULL UNIQUE,
    libelle         VARCHAR(160) NOT NULL,
    horizon_jours   INTEGER      NOT NULL,
    famille         VARCHAR(40)  NOT NULL,
    description     VARCHAR(500),
    cree_le         TIMESTAMPTZ  NOT NULL
);

CREATE TABLE version_modele (
    id                   UUID PRIMARY KEY,
    modele_id            UUID        NOT NULL REFERENCES modele (id),
    version              VARCHAR(32) NOT NULL,
    mlflow_run_id        VARCHAR(64),
    graine_simulation    INTEGER,
    graine_entrainement  INTEGER,
    rmse_saisonniere_mm  DOUBLE PRECISION,
    couverture_saison_pct DOUBLE PRECISION,
    statut               VARCHAR(16) NOT NULL,
    cree_le              TIMESTAMPTZ NOT NULL,
    publie_le            TIMESTAMPTZ,
    retire_le            TIMESTAMPTZ,
    CONSTRAINT uq_version_modele UNIQUE (modele_id, version)
);

CREATE INDEX idx_version_modele_statut ON version_modele (modele_id, statut);

CREATE TABLE calibration (
    id                      UUID PRIMARY KEY,
    modele_code             VARCHAR(64) NOT NULL,
    version                 VARCHAR(32) NOT NULL,
    strategie               VARCHAR(40) NOT NULL,
    niveau                  DOUBLE PRECISION NOT NULL,
    quantile_mm             DOUBLE PRECISION NOT NULL,
    fenetre_debut           DATE NOT NULL,
    fenetre_fin             DATE NOT NULL,
    nb_residus              INTEGER NOT NULL,
    couverture_observee_pct DOUBLE PRECISION
);

CREATE INDEX idx_calibration_modele ON calibration (modele_code, version, fenetre_fin DESC);

CREATE TABLE prediction (
    id                UUID PRIMARY KEY,
    parcel_id         UUID NOT NULL,
    modele_code       VARCHAR(64) NOT NULL,
    version           VARCHAR(32) NOT NULL,
    dose_mm           DOUBLE PRECISION NOT NULL,
    bas_mm            DOUBLE PRECISION NOT NULL,
    haut_mm           DOUBLE PRECISION NOT NULL,
    strategie         VARCHAR(40) NOT NULL,
    borne_inferieure  BOOLEAN NOT NULL DEFAULT FALSE,
    empreinte_entree  VARCHAR(128) NOT NULL,
    produite_le       TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_prediction_parcel ON prediction (parcel_id, produite_le DESC);

-- Catalogue initial : les cinq familles comparees dans le rapport, horizon 7 j
-- (horizon principal), plus le bilan FAO-56 servant de repli degrade.
INSERT INTO modele (id, code, libelle, horizon_jours, famille, description, cree_le) VALUES
  ('2f1d6a01-7c11-4f39-9a51-000000000001', 'lstm-h7',   'LSTM residuel',      7, 'LSTM',      'Meilleur RMSE 7 j (5,73 mm)',            now()),
  ('2f1d6a01-7c11-4f39-9a51-000000000002', 'tcn-h7',    'TCN residuel',       7, 'TCN',       'RMSE 7 j 5,98 mm',                       now()),
  ('2f1d6a01-7c11-4f39-9a51-000000000003', 'hybrid-h7', 'Hybride LSTM+arbre', 7, 'HYBRIDE',   'RMSE 7 j 6,33 mm',                       now()),
  ('2f1d6a01-7c11-4f39-9a51-000000000004', 'fao56-h7',  'Bilan FAO-56',       7, 'PHYSIQUE',  'Repli degrade, RMSE 7 j 8,62 mm avec sonde', now());

INSERT INTO version_modele (id, modele_id, version, mlflow_run_id, graine_simulation,
                            graine_entrainement, rmse_saisonniere_mm, couverture_saison_pct,
                            statut, cree_le, publie_le)
VALUES
  ('2f1d6a01-7c11-4f39-9a51-000000000011', '2f1d6a01-7c11-4f39-9a51-000000000001', '1.0.0',
   'run-lstm-h7-1', 42, 7, 5.73, 89.7, 'PROMUE', now(), now()),
  ('2f1d6a01-7c11-4f39-9a51-000000000012', '2f1d6a01-7c11-4f39-9a51-000000000002', '1.0.0',
   'run-tcn-h7-1', 42, 7, 5.98, 89.1, 'CANDIDATE', now(), NULL),
  ('2f1d6a01-7c11-4f39-9a51-000000000013', '2f1d6a01-7c11-4f39-9a51-000000000003', '1.0.0',
   'run-hybrid-h7-1', 42, 7, 6.33, 88.4, 'CANDIDATE', now(), NULL),
  ('2f1d6a01-7c11-4f39-9a51-000000000014', '2f1d6a01-7c11-4f39-9a51-000000000004', '1.0.0',
   NULL, NULL, NULL, 8.62, 62.0, 'PROMUE', now(), now());

INSERT INTO calibration (id, modele_code, version, strategie, niveau, quantile_mm,
                         fenetre_debut, fenetre_fin, nb_residus, couverture_observee_pct)
VALUES
  ('2f1d6a01-7c11-4f39-9a51-000000000021', 'lstm-h7', '1.0.0', 'CONFORMAL_GLISSANT',
   0.90, 9.35, CURRENT_DATE - 365, CURRENT_DATE - 1, 365, 89.7),
  ('2f1d6a01-7c11-4f39-9a51-000000000022', 'fao56-h7', '1.0.0', 'CONFORMAL_GLISSANT',
   0.90, 12.10, CURRENT_DATE - 365, CURRENT_DATE - 1, 365, 87.9);
