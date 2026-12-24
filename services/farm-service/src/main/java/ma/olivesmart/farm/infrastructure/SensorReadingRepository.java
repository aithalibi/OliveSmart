package ma.olivesmart.farm.infrastructure;

import ma.olivesmart.farm.domain.SensorReading;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SensorReadingRepository extends JpaRepository<SensorReading, Long> {

    List<SensorReading> findTop200ByParcelIdOrderByMeasuredAtDesc(UUID parcelId);

    List<SensorReading> findTop50BySensorIdOrderByMeasuredAtDesc(UUID sensorId);

    /** Dernier releve connu pour une parcelle : sert au calcul de fraicheur. */
    Optional<SensorReading> findFirstByParcelIdOrderByMeasuredAtDesc(UUID parcelId);
}
