package ma.olivesmart.sensor.infrastructure;

import ma.olivesmart.sensor.domain.Sensor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SensorRepository extends JpaRepository<Sensor, UUID> {

    List<Sensor> findByParcelIdOrderByInstalledAtAsc(UUID parcelId);

    Optional<Sensor> findBySerial(String serial);

    boolean existsBySerial(String serial);
}
