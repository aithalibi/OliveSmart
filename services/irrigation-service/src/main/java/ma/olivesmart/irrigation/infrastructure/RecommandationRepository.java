package ma.olivesmart.irrigation.infrastructure;

import java.util.List;
import java.util.UUID;

import ma.olivesmart.common.domain.irrigation.StatutRecommandation;
import ma.olivesmart.irrigation.domain.Recommandation;

import org.springframework.data.jpa.repository.JpaRepository;

/** Acces aux recommandations persistees. */
public interface RecommandationRepository extends JpaRepository<Recommandation, UUID> {

    /**
     * Historique d'une parcelle, du plus recent au plus ancien.
     *
     * @param parcelId parcelle concernee
     * @return recommandations de la parcelle
     */
    List<Recommandation> findByParcelIdOrderByGenereeLeDesc(UUID parcelId);

    /**
     * Historique d'une parcelle filtre sur le statut.
     *
     * @param parcelId parcelle concernee
     * @param statut   statut attendu
     * @return recommandations correspondantes
     */
    List<Recommandation> findByParcelIdAndStatutOrderByGenereeLeDesc(UUID parcelId,
                                                                     StatutRecommandation statut);

    /**
     * Recommandations dans un statut donne, toutes parcelles confondues.
     *
     * @param statut statut attendu
     * @return recommandations correspondantes
     */
    List<Recommandation> findByStatutOrderByGenereeLeDesc(StatutRecommandation statut);

    /** Toutes les recommandations, du plus recent au plus ancien. */
    List<Recommandation> findAllByOrderByGenereeLeDesc();
}
