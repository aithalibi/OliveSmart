-- Modele irrigation : recommandations, trace des regles de securite,
-- applications declarees, parametres de securite et entrees de recommandation.

CREATE TABLE recommandation (
    id                    UUID             PRIMARY KEY,
    parcel_id             UUID             NOT NULL,
    horizon_jours         INTEGER          NOT NULL,
    dose_mm               DOUBLE PRECISION NOT NULL,
    dose_brute_mm         DOUBLE PRECISION NOT NULL,
    dose_validee_mm       DOUBLE PRECISION,
    volume_m3_ha          DOUBLE PRECISION NOT NULL,
    intervalle_bas_mm     DOUBLE PRECISION NOT NULL,
    intervalle_haut_mm    DOUBLE PRECISION NOT NULL,
    niveau_nominal        BOOLEAN          NOT NULL DEFAULT TRUE,
    modele_code           VARCHAR(60)      NOT NULL,
    version_modele        VARCHAR(40)      NOT NULL,
    mode_calcul           VARCHAR(30)      NOT NULL,
    statut                VARCHAR(30)      NOT NULL,
    motif_blocage         VARCHAR(200),
    agronome_id           UUID,
    decide_le             TIMESTAMPTZ,
    commentaire_decision  VARCHAR(500),
    generee_le            TIMESTAMPTZ      NOT NULL DEFAULT now(),
    mise_a_jour_le        TIMESTAMPTZ      NOT NULL DEFAULT now(),
    CONSTRAINT ck_recommandation_horizon CHECK (horizon_jours IN (3, 7, 14)),
    CONSTRAINT ck_recommandation_mode CHECK (mode_calcul IN ('NOMINAL', 'DEGRADE_FAO_SONDE')),
    CONSTRAINT ck_recommandation_statut CHECK (statut IN ('GENEREE', 'BLOQUEE',
        'EN_ATTENTE_VALIDATION', 'VALIDEE', 'MODIFIEE', 'REJETEE', 'EXPIREE', 'APPLIQUEE'))
);

CREATE INDEX idx_recommandation_parcel ON recommandation (parcel_id, generee_le DESC);
CREATE INDEX idx_recommandation_statut ON recommandation (statut, generee_le DESC);

CREATE TABLE recommandation_entree (
    recommandation_id UUID          NOT NULL REFERENCES recommandation (id) ON DELETE CASCADE,
    position          INTEGER       NOT NULL,
    entree_json       VARCHAR(2000) NOT NULL,
    PRIMARY KEY (recommandation_id, position)
);

CREATE TABLE recommandation_regle (
    recommandation_id UUID        NOT NULL REFERENCES recommandation (id) ON DELETE CASCADE,
    position          INTEGER     NOT NULL,
    regle             VARCHAR(60) NOT NULL,
    PRIMARY KEY (recommandation_id, position)
);

CREATE TABLE decision_securite (
    id                UUID         PRIMARY KEY,
    recommandation_id UUID         NOT NULL REFERENCES recommandation (id) ON DELETE CASCADE,
    regle             VARCHAR(60)  NOT NULL,
    resultat          VARCHAR(20)  NOT NULL,
    detail            VARCHAR(300),
    position          INTEGER      NOT NULL,
    CONSTRAINT ck_decision_resultat CHECK (resultat IN ('PASSEE', 'BLOQUANTE', 'AJUSTEE'))
);

CREATE INDEX idx_decision_recommandation ON decision_securite (recommandation_id, position);

CREATE TABLE irrigation_appliquee (
    id                UUID             PRIMARY KEY,
    parcel_id         UUID             NOT NULL,
    recommandation_id UUID,
    debut             TIMESTAMPTZ      NOT NULL,
    duree_min         INTEGER          NOT NULL,
    debit_m3h         DOUBLE PRECISION NOT NULL,
    surface_ha        DOUBLE PRECISION NOT NULL,
    volume_m3         DOUBLE PRECISION NOT NULL,
    mm_equivalent     DOUBLE PRECISION NOT NULL,
    declaree_par      UUID,
    declaree_le       TIMESTAMPTZ      NOT NULL DEFAULT now(),
    CONSTRAINT ck_irrigation_duree CHECK (duree_min > 0),
    CONSTRAINT ck_irrigation_debit CHECK (debit_m3h > 0)
);

CREATE INDEX idx_irrigation_parcel ON irrigation_appliquee (parcel_id, debut DESC);

CREATE TABLE parametre_securite (
    id             UUID             PRIMARY KEY,
    code           VARCHAR(40)      NOT NULL,
    horizon_jours  INTEGER          NOT NULL,
    valeur         DOUBLE PRECISION NOT NULL,
    CONSTRAINT uq_parametre_code_horizon UNIQUE (code, horizon_jours)
);

-- Parametres par defaut : plafond de dose 9 mm/jour et age maximal de sonde 3 jours.
INSERT INTO parametre_securite (id, code, horizon_jours, valeur)
SELECT gen_random_uuid(), 'PLAFOND_DOSE', h, 9.0
FROM (VALUES (3), (7), (14)) AS horizons(h);

INSERT INTO parametre_securite (id, code, horizon_jours, valeur)
SELECT gen_random_uuid(), 'SONDE_PERIMEE', h, 3.0
FROM (VALUES (3), (7), (14)) AS horizons(h);
