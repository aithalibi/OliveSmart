package ma.olivesmart.sensor.infrastructure;

import ma.olivesmart.sensor.domain.SensorReading;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SensorReadingRepository extends JpaRepository<SensorReading, Long> {

    Optional<SensorReading> findFirstBySensorIdOrderByMeasuredAtDesc(UUID sensorId);

    Optional<SensorReading> findFirstBySensorIdAndMeasuredAtBeforeOrderByMeasuredAtDesc(UUID sensorId,
                                                                                      Instant measuredAt);

    List<SensorReading> findBySensorIdAndMeasuredAtBetweenOrderByMeasuredAtAsc(UUID sensorId,
                                                                                Instant from,
                                                                                Instant to);

    List<SensorReading> findBySensorIdOrderByMeasuredAtDesc(UUID sensorId);

    /**
     * Dernier releve de chaque sonde d'une parcelle, en une seule requete.
     */
    @Query("""
            SELECT r FROM SensorReading r
            WHERE r.parcelId = :parcelId
              AND r.measuredAt = (
                  SELECT MAX(r2.measuredAt) FROM SensorReading r2
                  WHERE r2.sensorId = r.sensorId
              )
            ORDER BY r.sensorId
            """)
    List<SensorReading> findLatestPerSensor(@Param("parcelId") UUID parcelId);
}
