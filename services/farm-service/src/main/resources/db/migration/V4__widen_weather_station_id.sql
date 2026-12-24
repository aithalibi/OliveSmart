-- La station d'une parcelle est identifiee par "parcel-" + UUID, soit 43
-- caracteres : la colonne VARCHAR(40) de V3 rendait tout releve meteo
-- impossible (ERROR: value too long for type character varying(40)).

ALTER TABLE weather_observation
    ALTER COLUMN station_id TYPE VARCHAR(64);
