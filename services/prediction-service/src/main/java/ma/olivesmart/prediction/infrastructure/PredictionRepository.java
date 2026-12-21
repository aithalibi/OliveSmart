package ma.olivesmart.prediction.infrastructure;

import java.util.List;
import java.util.UUID;

import ma.olivesmart.prediction.domain.Prediction;

import org.springframework.data.jpa.repository.JpaRepository;

/** Historique des predictions, conserve pour la tracabilite et l'audit. */
public interface PredictionRepository extends JpaRepository<Prediction, UUID> {

    List<Prediction> findByParcelIdOrderByProduiteLeDesc(UUID parcelId);

    List<Prediction> findTop100ByOrderByProduiteLeDesc();
}
