package ma.olivesmart.notification.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import ma.olivesmart.notification.domain.Abonnement;
import ma.olivesmart.notification.domain.Alerte;
import ma.olivesmart.notification.domain.Canal;
import ma.olivesmart.notification.domain.Envoi;
import ma.olivesmart.notification.domain.Gabarit;
import ma.olivesmart.notification.domain.StatutEnvoi;

import java.time.Instant;
import java.util.UUID;

/** Contrats REST du service de notification. */
public final class NotificationDtos {

    private NotificationDtos() {
    }

    /** Creation d'un abonnement. */
    public record SubscriptionRequest(
            @NotNull(message = "type obligatoire") String type,
            @NotNull(message = "canal obligatoire") Canal canal,
            @NotBlank(message = "adresse obligatoire") @Email String adresse) {
    }

    public record SubscriptionView(UUID id, UUID userId, String type, Canal canal,
                                   String adresse, boolean actif, Instant createdAt) {

        public static SubscriptionView of(Abonnement a) {
            return new SubscriptionView(a.getId(), a.getUtilisateurId(), a.getTypeAlerte(),
                    a.getCanal(), a.getAdresse(), a.isActif(), a.getCreeLe());
        }
    }

    /** Notification adressee a un utilisateur, tous canaux confondus. */
    public record NotifyRequest(
            @NotNull(message = "type obligatoire") String type,
            @NotBlank(message = "titre obligatoire") String titre,
            @NotBlank(message = "message obligatoire") String message,
            UUID parcelId,
            java.util.Map<String, String> variables) {
    }

    public record SendView(UUID id, Canal channel, String recipient, String subject,
                           StatutEnvoi status, int attempts, String error, Instant sentAt) {

        public static SendView of(Envoi e) {
            return new SendView(e.getId(), e.getCanal(), e.getDestinataire(), e.getSujet(),
                    e.getStatut(), e.getTentatives(), e.getErreur(), e.getEnvoyeLe());
        }
    }

    public record AlertView(UUID id, String type, UUID parcelId, String severity, String title,
                            String message, Instant createdAt, Instant processedAt,
                            int sentCount, int failedCount) {

        public static AlertView of(Alerte a, int sent, int failed) {
            return new AlertView(a.getId(), a.getTypeAlerte(), a.getParcelId(), a.getGravite(),
                    a.getTitre(), a.getMessage(), a.getCreeLe(), a.getTraiteeLe(), sent, failed);
        }
    }

    public record TemplateView(UUID id, String code, Canal canal, String subject, String body) {

        public static TemplateView of(Gabarit g) {
            return new TemplateView(g.getId(), g.getCode(), g.getCanal(), g.getSujet(),
                    g.getCorps());
        }
    }
}
