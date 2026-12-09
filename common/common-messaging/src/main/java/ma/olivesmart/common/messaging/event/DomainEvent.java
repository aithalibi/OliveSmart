package ma.olivesmart.common.messaging.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Enveloppe commune a tous les evenements metier.
 *
 * @param eventId       identifiant unique, sert a l'idempotence cote consommateur
 * @param eventType     nom stable de l'evenement, par exemple {@code RecommendationIssued}
 * @param occurredAt    horodatage de production
 * @param parcelId      parcelle concernee, si applicable
 * @param correlationId identifiant de la requete d'origine, pour le suivi de bout en bout
 */
public record DomainEvent<T>(
        UUID eventId,
        String eventType,
        Instant occurredAt,
        UUID parcelId,
        String correlationId,
        T payload
) {

    public static <T> DomainEvent<T> of(String eventType, UUID parcelId, String correlationId, T payload) {
        return new DomainEvent<>(UUID.randomUUID(), eventType, Instant.now(), parcelId, correlationId, payload);
    }
}
