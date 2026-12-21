-- Initialisation du conteneur PostGIS dedie a farm-service.
-- L'extension est deja presente dans l'image, on s'assure seulement qu'elle
-- est activee dans la base metier et que le role applicatif peut l'utiliser.

CREATE ROLE farm_svc LOGIN PASSWORD 'farm_dev_pwd';
CREATE DATABASE farmdb OWNER farm_svc;

\connect farmdb
CREATE EXTENSION IF NOT EXISTS postgis;
GRANT ALL ON SCHEMA public TO farm_svc;
