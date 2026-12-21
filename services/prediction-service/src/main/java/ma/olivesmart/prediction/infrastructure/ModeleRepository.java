package ma.olivesmart.prediction.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import ma.olivesmart.prediction.domain.Modele;

import org.springframework.data.jpa.repository.JpaRepository;

/** Acces aux agregats du service de prediction. */
public interface ModeleRepository extends JpaRepository<Modele, UUID> {

    Optional<Modele> findByCode(String code);

    List<Modele> findAllByOrderByCodeAsc();

    Optional<Modele> findByHorizonJoursAndFamille(int horizonJours, String famille);
}
