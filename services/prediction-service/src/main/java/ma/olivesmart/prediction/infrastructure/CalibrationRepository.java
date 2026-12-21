package ma.olivesmart.prediction.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import ma.olivesmart.prediction.domain.CalibrationConforme;

import org.springframework.data.jpa.repository.JpaRepository;

/** Calibrations conformes enregistrees par modele et version. */
public interface CalibrationRepository extends JpaRepository<CalibrationConforme, UUID> {

    Optional<CalibrationConforme> findFirstByModeleCodeAndVersionOrderByFenetreFinDesc(
            String modeleCode, String version);

    List<CalibrationConforme> findByModeleCodeOrderByFenetreFinDesc(String modeleCode);
}
