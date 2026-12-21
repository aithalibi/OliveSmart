package ma.olivesmart.farm.infrastructure;

import ma.olivesmart.farm.domain.Affectation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface AffectationRepository extends JpaRepository<Affectation, UUID> {

    List<Affectation> findByParcelIdOrderByDebutDesc(UUID parcelId);

    /**
     * Affectation couvrant le jour demande, la plus recente d'abord.
     * Le tri en memoire est fait par l'appelant : les bornes ouvertes
     * ({@code ends_on} null) ne s'expriment pas en requete derivee.
     */
    List<Affectation> findByParcelIdAndDebutLessThanEqualOrderByDebutDesc(UUID parcelId, LocalDate day);
}
