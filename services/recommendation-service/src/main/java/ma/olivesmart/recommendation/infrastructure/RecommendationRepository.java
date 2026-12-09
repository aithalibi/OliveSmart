package ma.olivesmart.recommendation.infrastructure;

import java.util.UUID;

import ma.olivesmart.recommendation.domain.Recommendation;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Acces aux recommandations persistees. */
public interface RecommendationRepository extends JpaRepository<Recommendation, UUID> {

    /**
     * Historique d'une parcelle, du plus recent au plus ancien.
     *
     * @param parcelId parcelle concernee
     * @param pageable pagination
     * @return page de recommandations
     */
    Page<Recommendation> findByParcelIdOrderByIssuedAtDesc(UUID parcelId, Pageable pageable);
}
