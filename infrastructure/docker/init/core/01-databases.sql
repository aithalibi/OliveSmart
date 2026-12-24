-- Initialisation de l'unique conteneur PostgreSQL du MVP OliveSmart.
-- Chaque service garde sa propre base : aucun acces croise entre services.
-- Execute une seule fois, au premier demarrage du volume, via
-- docker-entrypoint-initdb.d (la base "postgres" sert de point d'entree).

-- Roles applicatifs : un role par service, principe du moindre privilege.
-- Mots de passe reserves au developpement local ; le deploiement reel les
-- remplace par des secrets injectes.
CREATE ROLE auth_svc  LOGIN PASSWORD 'auth_dev_pwd';
CREATE ROLE farm_svc  LOGIN PASSWORD 'farm_dev_pwd';
CREATE ROLE irrig_svc LOGIN PASSWORD 'irrig_dev_pwd';

CREATE DATABASE authdb  OWNER auth_svc;
CREATE DATABASE farmdb  OWNER farm_svc;
CREATE DATABASE irrigdb OWNER irrig_svc;

GRANT ALL ON SCHEMA public TO auth_svc;
GRANT ALL ON SCHEMA public TO farm_svc;
GRANT ALL ON SCHEMA public TO irrig_svc;