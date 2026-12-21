-- Abonnements, gabarits, alertes et journal des envois.
-- Aucune contrainte de cle etrangere vers les autres services : la
-- communication inter-services passe exclusivement par le bus (T2.13).

CREATE TABLE abonnement (
    id         UUID PRIMARY KEY,
    user_id    UUID NOT NULL,
    type_alerte VARCHAR(64) NOT NULL,
    canal      VARCHAR(16) NOT NULL,
    adresse    VARCHAR(160) NOT NULL,
    actif      BOOLEAN NOT NULL DEFAULT TRUE,
    cree_le    TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_abonnement_user ON abonnement (user_id);
CREATE INDEX idx_abonnement_type ON abonnement (type_alerte, actif);

CREATE TABLE gabarit (
    id    UUID PRIMARY KEY,
    code  VARCHAR(64) NOT NULL,
    canal VARCHAR(16) NOT NULL,
    sujet VARCHAR(160),
    corps VARCHAR(2000) NOT NULL,
    CONSTRAINT uk_gabarit_code_canal UNIQUE (code, canal)
);

CREATE TABLE alerte (
    id          UUID PRIMARY KEY,
    type_alerte VARCHAR(64) NOT NULL,
    parcel_id   UUID,
    gravite     VARCHAR(16) NOT NULL,
    titre       VARCHAR(160) NOT NULL,
    message     VARCHAR(1000) NOT NULL,
    variables   VARCHAR(2000),
    cree_le     TIMESTAMPTZ NOT NULL,
    traitee_le  TIMESTAMPTZ
);

CREATE INDEX idx_alerte_type ON alerte (type_alerte, cree_le DESC);

CREATE TABLE envoi (
    id           UUID PRIMARY KEY,
    alerte_id    UUID NOT NULL REFERENCES alerte (id),
    user_id      UUID,
    canal        VARCHAR(16) NOT NULL,
    destinataire VARCHAR(160) NOT NULL,
    sujet        VARCHAR(160),
    corps        VARCHAR(2000) NOT NULL,
    statut       VARCHAR(16) NOT NULL,
    tentatives   INTEGER NOT NULL DEFAULT 0,
    erreur       VARCHAR(500),
    cree_le      TIMESTAMPTZ NOT NULL,
    envoye_le    TIMESTAMPTZ
);

CREATE INDEX idx_envoi_alerte ON envoi (alerte_id, cree_le);

INSERT INTO gabarit (id, code, canal, sujet, corps) VALUES
    ('11111111-1111-1111-1111-111111111101', 'recommendationAwaitingValidation', 'EMAIL',
     'OliveSmart - recommandation a valider',
     'Une recommandation de {dose} mm attend votre validation pour la parcelle {parcelle}.'),
    ('11111111-1111-1111-1111-111111111102', 'recommendationAwaitingValidation', 'SMS',
     NULL,
     'OliveSmart : {dose} mm a valider sur la parcelle {parcelle}.'),
    ('11111111-1111-1111-1111-111111111103', 'probeStale', 'EMAIL',
     'OliveSmart - sonde indisponible',
     'La sonde de la parcelle {parcelle} n''a rien transmis depuis plus de {jours} jours.'),
    ('11111111-1111-1111-1111-111111111104', 'probeStale', 'WHATSAPP',
     NULL,
     'Sonde muette sur {parcelle} depuis {jours} jours : irrigation suspendue.'),
    ('11111111-1111-1111-1111-111111111105', 'qualityDegraded', 'EMAIL',
     'OliveSmart - qualite du modele degradee',
     'Le modele {modele} depasse le seuil {metrique} : {valeur} (seuil {seuil}).');
