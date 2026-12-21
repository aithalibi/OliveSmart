package ma.olivesmart.notification.domain;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationDomainTest {

    @Test
    void templateSubstitutesKnownVariablesAndKeepsUnknownOnes() {
        Gabarit gabarit = new Gabarit(UUID.randomUUID(), "probeStale", Canal.SMS, null,
                "Sonde muette sur {parcelle} depuis {jours} jours ({inconnu})");

        String rendered = gabarit.rendre(Map.of("parcelle", "P-12", "jours", "4"));

        assertThat(rendered).isEqualTo("Sonde muette sur P-12 depuis 4 jours ({inconnu})");
    }

    @Test
    void sendIsMarkedSentAndNotTerminalOnFailure() {
        Envoi envoi = new Envoi(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                Canal.EMAIL, "agro@example.ma", "Sujet", "Corps");

        assertThat(envoi.getStatut()).isEqualTo(StatutEnvoi.EN_ATTENTE);
        envoi.marquerEchec("SMTP timeout", 3);
        assertThat(envoi.getStatut()).isEqualTo(StatutEnvoi.ECHEC);
        assertThat(envoi.isTermine()).isFalse();
        assertThat(envoi.getTentatives()).isEqualTo(1);

        envoi.marquerEnvoye();
        assertThat(envoi.getStatut()).isEqualTo(StatutEnvoi.ENVOYE);
        assertThat(envoi.isTermine()).isTrue();
        assertThat(envoi.getErreur()).isNull();
    }

    @Test
    void sendIsAbandonedOnceMaxAttemptsReached() {
        Envoi envoi = new Envoi(UUID.randomUUID(), UUID.randomUUID(), null, Canal.WHATSAPP,
                "+212600000000", null, "Corps");

        envoi.marquerEchec("injoignable", 2);
        envoi.marquerEchec("injoignable", 2);

        assertThat(envoi.getStatut()).isEqualTo(StatutEnvoi.ABANDONNE);
        assertThat(envoi.getTentatives()).isEqualTo(2);
        assertThat(envoi.isTermine()).isTrue();
    }

    @Test
    void subscriptionCanBeToggled() {
        Abonnement abonnement = new Abonnement(UUID.randomUUID(), UUID.randomUUID(),
                "probeStale", Canal.WHATSAPP, "+212600000000");

        assertThat(abonnement.isActif()).isTrue();
        abonnement.desactiver();
        assertThat(abonnement.isActif()).isFalse();
        abonnement.activer();
        assertThat(abonnement.isActif()).isTrue();
    }

    @Test
    void alertTypeIsDerivedFromRoutingKey() {
        assertThat(Alerte.typeFor("analytics.quality.degraded")).isEqualTo("degraded");
        assertThat(Alerte.typeFor("probeStale")).isEqualTo("probeStale");
    }
}
