package ma.olivesmart.farm.infrastructure;

import ma.olivesmart.farm.domain.ProfilAgronomique;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ProfilRepository extends JpaRepository<ProfilAgronomique, UUID> {

    Optional<ProfilAgronomique> findByParcelId(UUID parcelId);
}
