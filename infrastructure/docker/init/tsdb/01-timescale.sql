-- Initialisation du conteneur TimescaleDB dedie aux series temporelles.
-- Utilise par weather-service (weatherdb), forecast-service (forecastdb),
-- sensor-service (sensordb) et monitoring-service (monitoringdb).
-- L'extension est activee dans chaque base ; les hypertables sont creees
-- par les migrations Flyway de chaque service, car elles dependent de la
-- cle temporelle propre a chaque domaine.

\connect postgres
CREATE EXTENSION IF NOT EXISTS timescaledb;

CREATE DATABASE weatherdb;
CREATE DATABASE forecastdb;
CREATE DATABASE sensordb;
CREATE DATABASE monitoringdb;

\connect weatherdb
CREATE EXTENSION IF NOT EXISTS timescaledb;

\connect forecastdb
CREATE EXTENSION IF NOT EXISTS timescaledb;

\connect sensordb
CREATE EXTENSION IF NOT EXISTS timescaledb;

\connect monitoringdb
CREATE EXTENSION IF NOT EXISTS timescaledb;
