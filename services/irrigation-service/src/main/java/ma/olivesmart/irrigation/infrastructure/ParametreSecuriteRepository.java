package ma.olivesmart.irrigation.infrastructure;

import ma.olivesmart.irrigation.domain.ParametreSecurite;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParametreSecuriteRepository extends JpaRepository<ParametreSecurite, UUID> {

    Optional<ParametreSecurite> findByCodeAndHorizonJours(String code, int horizonJours);

    List<ParametreSecurite> findAllByOrderByCodeAscHorizonJoursAsc();
}
