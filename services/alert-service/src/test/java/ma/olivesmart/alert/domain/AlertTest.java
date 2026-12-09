package ma.olivesmart.alert.domain;

import ma.olivesmart.common.domain.exception.DomainException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

class AlertTest {

    private static final UUID PARCEL = UUID.randomUUID();

    private static Alert alert() {
        return new Alert(UUID.randomUUID(), PARCEL, Severity.WARNING, "SENSOR_STALE",
                "Capteur muet depuis 48 h");
    }

    @Nested
    @DisplayName("cycle de vie")
    class Lifecycle {

        @Test
        @DisplayName("une alerte nait OUVERTE et horodatee")
        void bornOpen() {
            Alert alert = alert();

            assertThat(alert.getStatus()).isEqualTo(AlertStatus.OPEN);
            assertThat(alert.isOpen()).isTrue();
            assertThat(alert.getRaisedAt()).isNotNull();
            assertThat(alert.getParcelId()).isEqualTo(PARCEL);
            assertThat(alert.getAcknowledgedAt()).isNull();
            assertThat(alert.getAcknowledgedBy()).isNull();
        }

        @Test
        @DisplayName("l'acquittement passe le statut a ACKNOWLEDGED et horodate")
        void acknowledgeSetsStatusAndTimestamp() {
            Alert alert = alert();
            UUID actor = UUID.randomUUID();
            Instant before = Instant.now();

            alert.acknowledge(actor);

            assertThat(alert.getStatus()).isEqualTo(AlertStatus.ACKNOWLEDGED);
            assertThat(alert.isOpen()).isFalse();
            assertThat(alert.getAcknowledgedBy()).isEqualTo(actor);
            assertThat(alert.getAcknowledgedAt()).isNotNull().isAfterOrEqualTo(before);
        }

        @Test
        @DisplayName("un second acquittement est refuse avec ALERT_ALREADY_ACKNOWLEDGED")
        void doubleAcknowledgeRejected() {
            Alert alert = alert();
            alert.acknowledge(UUID.randomUUID());

            Throwable thrown = catchThrowable(() -> alert.acknowledge(UUID.randomUUID()));

            assertThat(thrown)
                    .isInstanceOf(DomainException.class)
                    .extracting(e -> ((DomainException) e).getCode())
                    .isEqualTo("ALERT_ALREADY_ACKNOWLEDGED");
        }

        @Test
        @DisplayName("un acquittement sans auteur est refuse")
        void acknowledgeRequiresActor() {
            assertThatThrownBy(() -> alert().acknowledge(null))
                    .isInstanceOf(DomainException.class)
                    .extracting(e -> ((DomainException) e).getCode())
                    .isEqualTo("ALERT_ACTOR_REQUIRED");
        }
    }

    @Nested
    @DisplayName("validation a la construction")
    class Validation {

        @Test
        @DisplayName("seules INFO, WARNING et CRITICAL sont des gravites valides")
        void severityValues() {
            assertThat(Severity.values())
                    .containsExactly(Severity.INFO, Severity.WARNING, Severity.CRITICAL);
        }

        @Test
        @DisplayName("une gravite absente est rejetee")
        void rejectsMissingSeverity() {
            assertThatThrownBy(() -> new Alert(UUID.randomUUID(), PARCEL, null, "DOSE_CAPPED", "Dose plafonnee"))
                    .isInstanceOf(DomainException.class)
                    .extracting(e -> ((DomainException) e).getCode())
                    .isEqualTo("ALERT_SEVERITY_INVALID");
        }

        @Test
        @DisplayName("un code vide ou mal forme est rejete")
        void rejectsInvalidCode() {
            assertThatThrownBy(() -> new Alert(UUID.randomUUID(), PARCEL, Severity.INFO, " ", "message"))
                    .isInstanceOf(DomainException.class)
                    .extracting(e -> ((DomainException) e).getCode())
                    .isEqualTo("ALERT_CODE_REQUIRED");

            assertThatThrownBy(() -> new Alert(UUID.randomUUID(), PARCEL, Severity.INFO, "code-invalide", "message"))
                    .isInstanceOf(DomainException.class)
                    .extracting(e -> ((DomainException) e).getCode())
                    .isEqualTo("ALERT_CODE_INVALID");
        }

        @Test
        @DisplayName("une parcelle absente ou un message vide est rejete")
        void rejectsMissingParcelAndMessage() {
            assertThatThrownBy(() -> new Alert(UUID.randomUUID(), null, Severity.INFO, "CODE", "message"))
                    .isInstanceOf(DomainException.class)
                    .extracting(e -> ((DomainException) e).getCode())
                    .isEqualTo("ALERT_PARCEL_REQUIRED");

            assertThatThrownBy(() -> new Alert(UUID.randomUUID(), PARCEL, Severity.INFO, "CODE", "  "))
                    .isInstanceOf(DomainException.class)
                    .extracting(e -> ((DomainException) e).getCode())
                    .isEqualTo("ALERT_MESSAGE_REQUIRED");
        }
    }
}
