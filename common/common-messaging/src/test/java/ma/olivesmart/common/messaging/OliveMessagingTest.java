package ma.olivesmart.common.messaging;

import ma.olivesmart.common.messaging.event.IrrigationApplicationEvent;
import ma.olivesmart.common.messaging.event.RecommendationDecisionEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Contrat de routage et tolerance aux pannes du bus d'evenements.
 *
 * <p>La regle structurante : un broker indisponible ne doit jamais faire echouer
 * une publication cote metier.</p>
 */
class OliveMessagingTest {

    @Test
    void valideeEtModifieePartagentLaMemeCleDeRoutage() {
        assertThat(OliveMessaging.routingKeyForDecision("VALIDEE"))
                .isEqualTo(OliveMessaging.ROUTING_VALIDEE);
        assertThat(OliveMessaging.routingKeyForDecision("MODIFIEE"))
                .isEqualTo(OliveMessaging.ROUTING_VALIDEE);
    }

    @Test
    void rejeteeEmprunteUneCleDistincte() {
        assertThat(OliveMessaging.routingKeyForDecision("REJETEE"))
                .isEqualTo(OliveMessaging.ROUTING_REJETEE)
                .isNotEqualTo(OliveMessaging.ROUTING_VALIDEE);
    }

    @Test
    void uneDecisionInconnueEstTraiteeCommeUnRejet() {
        assertThat(OliveMessaging.routingKeyForDecision("PAS_UNE_DECISION"))
                .isEqualTo(OliveMessaging.ROUTING_REJETEE);
    }

    @Test
    void leMotifDeDecisionCouvreLesDeuxCles() {
        assertThat(OliveMessaging.routingKeyForDecision("VALIDEE"))
                .matches(OliveMessaging.ROUTING_DECISION_PATTERN.replace("*", ".*"));
        assertThat(OliveMessaging.routingKeyForDecision("REJETEE"))
                .matches(OliveMessaging.ROUTING_DECISION_PATTERN.replace("*", ".*"));
    }

    @Test
    void lePublieurInactifNeFaitRienEtNeCompteAucunEchec() {
        EventPublisher publisher = EventPublisher.noop();
        AtomicInteger failures = publisher.failureCount();

        assertThatCode(() -> {
            publisher.publishRecommendationDecision(decisionEvent());
            publisher.publishIrrigationApplication(applicationEvent());
        }).doesNotThrowAnyException();

        assertThat(failures.get()).isZero();
        assertThat(publisher.newEventId()).isNotNull();
    }

    private static RecommendationDecisionEvent decisionEvent() {
        return new RecommendationDecisionEvent(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), "VALIDEE", 2.9, UUID.randomUUID(), null, Instant.now());
    }

    private static IrrigationApplicationEvent applicationEvent() {
        return new IrrigationApplicationEvent(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), null, Instant.now(), 180, 3.0, 9.0, 0.5, UUID.randomUUID());
    }
}
