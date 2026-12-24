package ma.olivesmart.farm.infrastructure;

import ma.olivesmart.farm.domain.Sensor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SensorRepository extends JpaRepository<Sensor, UUID> {

    List<Sensor> findByParcelIdOrderByInstalledAtDesc(UUID parcelId);

    Optional<Sensor> findBySerial(String serial);
}
