-- Initialisation des bases OLTP d'OliveSmart Maroc.
-- Chaque service possede sa propre base : aucun acces croise, conformement au PDF (T1.4).
-- Execute une seule fois, au premier demarrage du volume postgres-core, via
-- docker-entrypoint-initdb.d (la base par defaut de l'image sert de point d'entree).

-- Roles applicatifs : un role par service, principe du moindre privilege.
-- Les mots de passe proviennent de l'environnement au deploiement reel ;
-- ceux-ci sont volontairement reserves au developpement local.
CREATE ROLE auth_svc   LOGIN PASSWORD 'auth_dev_pwd';
CREATE ROLE reco_svc   LOGIN PASSWORD 'reco_dev_pwd';
CREATE ROLE alert_svc  LOGIN PASSWORD 'alert_dev_pwd';
CREATE ROLE report_svc LOGIN PASSWORD 'report_dev_pwd';

CREATE DATABASE authdb   OWNER auth_svc;
CREATE DATABASE recodb   OWNER reco_svc;
CREATE DATABASE alertdb  OWNER alert_svc;
CREATE DATABASE reportdb OWNER report_svc;
