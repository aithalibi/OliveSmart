-- Initialisation du conteneur PostGIS dedie a parcel-service.
-- L'extension est deja presente dans l'image, on s'assure seulement qu'elle
-- est activee dans la base metier et que le role applicatif peut l'utiliser.

CREATE ROLE parcel_svc LOGIN PASSWORD 'parcel_dev_pwd';
CREATE DATABASE parceldb OWNER parcel_svc;

\connect parceldb
CREATE EXTENSION IF NOT EXISTS postgis;
GRANT ALL ON SCHEMA public TO parcel_svc;
