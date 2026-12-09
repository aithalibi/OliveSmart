package ma.olivesmart.recommendation.api;

import java.util.UUID;

import jakarta.validation.Valid;

import ma.olivesmart.recommendation.api.RecommendationDtos.RecommendationRequest;
import ma.olivesmart.recommendation.api.RecommendationDtos.RecommendationResponse;
import ma.olivesmart.recommendation.application.RecommendationService;

import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Exposition REST du moteur de recommandation de dose. */
@RestController
@RequestMapping("/api/v1/recommendations")
public class RecommendationController {

    private final RecommendationService service;

    public RecommendationController(RecommendationService service) {
        this.service = service;
    }

    /**
     * Emet une recommandation de dose.
     *
     * @param request demande validee
     * @return 201 avec la recommandation
     */
    @PostMapping
    public ResponseEntity<RecommendationResponse> create(@Valid @RequestBody RecommendationRequest request) {
        String correlationId = MDC.get("requestId");
        RecommendationResponse response = service.recommend(
                request.parcelId(), request.horizonDays(), request.mode(), correlationId);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Historique des recommandations d'une parcelle.
     *
     * @param parcelId parcelle concernee
     * @param page     index de page, a partir de 0
     * @param size     taille de page, 20 par defaut
     * @return page de recommandations
     */
    @GetMapping
    public Page<RecommendationResponse> history(@RequestParam UUID parcelId,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return service.history(parcelId, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
    }

    /**
     * Detail d'une recommandation.
     *
     * @param id identifiant
     * @return la recommandation
     */
    @GetMapping("/{id}")
    public RecommendationResponse findById(@PathVariable UUID id) {
        return service.findById(id);
    }
}
