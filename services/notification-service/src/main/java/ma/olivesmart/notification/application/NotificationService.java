package ma.olivesmart.notification.application;

import ma.olivesmart.common.domain.exception.DomainException;
import ma.olivesmart.notification.api.NotificationDtos.AlertView;
import ma.olivesmart.notification.api.NotificationDtos.NotifyRequest;
import ma.olivesmart.notification.api.NotificationDtos.SendView;
import ma.olivesmart.notification.api.NotificationDtos.SubscriptionRequest;
import ma.olivesmart.notification.api.NotificationDtos.SubscriptionView;
import ma.olivesmart.notification.domain.Abonnement;
import ma.olivesmart.notification.domain.Alerte;
import ma.olivesmart.notification.domain.Canal;
import ma.olivesmart.notification.domain.Envoi;
import ma.olivesmart.notification.domain.Gabarit;
import ma.olivesmart.notification.domain.StatutEnvoi;
import ma.olivesmart.notification.infrastructure.AbonnementRepository;
import ma.olivesmart.notification.infrastructure.AlerteRepository;
import ma.olivesmart.notification.infrastructure.EnvoiRepository;
import ma.olivesmart.notification.infrastructure.GabaritRepository;
import ma.olivesmart.notification.infrastructure.NotificationChannel;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Diffusion des notifications.
 *
 * <p>Une alerte metier est traduite en un envoi par abonnement actif. Le
 * gabarit du couple (type, canal) fournit le texte ; en son absence un message
 * de repli reprend le titre et le corps de l'alerte, de sorte qu'aucune
 * notification ne soit perdue.</p>
 */
@Service
@Transactional
public class NotificationService {

    static final int MAX_TENTATIVES = 3;

    private final AbonnementRepository abonnements;
    private final GabaritRepository gabarits;
    private final AlerteRepository alertes;
    private final EnvoiRepository envois;
    private final Map<Canal, NotificationChannel> channels;

    public NotificationService(AbonnementRepository abonnements, GabaritRepository gabarits,
                               AlerteRepository alertes, EnvoiRepository envois,
                               Map<Canal, NotificationChannel> channels) {
        this.abonnements = abonnements;
        this.gabarits = gabarits;
        this.alertes = alertes;
        this.envois = envois;
        this.channels = channels;
    }

    public SubscriptionView subscribe(UUID utilisateurId, SubscriptionRequest request) {
        Abonnement abonnement = new Abonnement(UUID.randomUUID(), utilisateurId,
                request.type(), request.canal(), request.adresse());
        return SubscriptionView.of(abonnements.save(abonnement));
    }

    @Transactional(readOnly = true)
    public List<SubscriptionView> subscriptions(UUID utilisateurId) {
        return abonnements.findByUtilisateurIdOrderByCreeLeDesc(utilisateurId).stream()
                .map(SubscriptionView::of)
                .toList();
    }

    /** Desactive un abonnement de l'utilisateur courant. */
    public SubscriptionView unsubscribe(UUID utilisateurId, UUID subscriptionId) {
        Abonnement abonnement = abonnements.findById(subscriptionId)
                .filter(a -> a.getUtilisateurId().equals(utilisateurId))
                .orElseThrow(() -> new DomainException("ABONNEMENT_INCONNU",
                        "Abonnement inconnu : " + subscriptionId));
        abonnement.desactiver();
        return SubscriptionView.of(abonnements.save(abonnement));
    }

    /**
     * Notifie une alerte a tous les abonnes de son type.
     *
     * @param request alerte a diffuser
     * @param parcelleId parcelle rattachee, peut etre null
     * @return alertes creees et envois effectues
     */
    public NotificationResult notify(NotifyRequest request, UUID parcelleId) {
        Alerte alerte = new Alerte(UUID.randomUUID(), request.type(), parcelleId, "INFO",
                request.titre(), request.message());
        alertes.save(alerte);
        List<Envoi> effectues = dispatch(alerte,
                request.variables() == null ? Map.of() : request.variables());
        alerte.marquerTraitee();
        alertes.save(alerte);
        return new NotificationResult(AlertView.of(alerte, countSent(effectues),
                failed(effectues)), effectues.stream().map(SendView::of).toList());
    }

    /**
     * Traite une alerte issue du bus d'evenements.
     *
     * @param type        type d'alerte (cle de routage raccourcie)
     * @param parcelleId  parcelle concernee
     * @param gravite     gravite (INFO, WARNING, CRITICAL)
     * @param titre       titre du message
     * @param message     corps par defaut
     * @param variables   variables de substitution des gabarits
     */
    public void handle(String type, UUID parcelleId, String gravite, String titre, String message,
                       Map<String, String> variables) {
        Alerte alerte = new Alerte(UUID.randomUUID(), type, parcelleId, gravite, titre, message);
        alerte.definirVariables(String.join(",", variables.keySet()));
        alertes.save(alerte);
        dispatch(alerte, variables);
        alerte.marquerTraitee();
        alertes.save(alerte);
    }

    /**
     * Rejoue les envois en echec d'une alerte.
     *
     * @param alerteId alerte concernee
     * @return envois mis a jour
     */
    public List<SendView> retry(UUID alerteId) {
        Alerte alerte = alertes.findById(alerteId)
                .orElseThrow(() -> new DomainException("ALERTE_INCONNUE",
                        "Alerte inconnue : " + alerteId));
        List<Envoi> enEchec = envois.findByAlerteIdOrderByCreeLeAsc(alerte.getId()).stream()
                .filter(e -> e.getStatut() == StatutEnvoi.ECHEC)
                .toList();
        for (Envoi envoi : enEchec) {
            deliver(envoi, alerte.getId());
        }
        return enEchec.stream().map(SendView::of).toList();
    }

    @Transactional(readOnly = true)
    public List<AlertView> alerts(boolean onlyPending) {
        List<Alerte> found = onlyPending
                ? alertes.findByTraiteeLeIsNullOrderByCreeLeDesc()
                : alertes.findAllByOrderByCreeLeDesc();
        return found.stream()
                .map(a -> {
                    List<Envoi> journal = envois.findByAlerteIdOrderByCreeLeAsc(a.getId());
                    return AlertView.of(a, countSent(journal), failed(journal));
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SendView> sends(UUID alerteId) {
        return envois.findByAlerteIdOrderByCreeLeAsc(alerteId).stream()
                .map(SendView::of)
                .toList();
    }

    private List<Envoi> dispatch(Alerte alerte, Map<String, String> variables) {
        List<Abonnement> abonnes = abonnements.findByTypeAlerteAndActifTrue(alerte.getTypeAlerte());
        return abonnes.stream()
                .map(a -> createAndDeliver(alerte, a, variables))
                .flatMap(Optional::stream)
                .toList();
    }

    private Optional<Envoi> createAndDeliver(Alerte alerte, Abonnement abonnement,
                                            Map<String, String> variables) {
        Gabarit gabarit = gabarits.findByCodeAndCanal(alerte.getTypeAlerte(), abonnement.getCanal())
                .orElse(null);
        String corps = gabarit != null
                ? gabarit.rendre(withFallback(variables, alerte))
                : alerte.getMessage();
        String sujet = gabarit != null && gabarit.getSujet() != null
                ? gabarit.getSujet()
                : alerte.getTitre();
        Envoi envoi = new Envoi(UUID.randomUUID(), alerte.getId(), abonnement.getUtilisateurId(),
                abonnement.getCanal(), abonnement.getAdresse(), sujet, corps);
        envois.save(envoi);
        deliver(envoi, alerte.getId());
        return Optional.of(envoi);
    }

    private void deliver(Envoi envoi, UUID alerteId) {
        NotificationChannel channel = channels.get(envoi.getCanal());
        if (channel == null) {
            envoi.marquerEchec("Aucune passerelle pour le canal " + envoi.getCanal(),
                    MAX_TENTATIVES);
        } else {
            NotificationChannel.Resultat resultat =
                    channel.envoyer(envoi.getDestinataire(), envoi.getSujet(), envoi.getCorps());
            if (resultat.succes()) {
                envoi.marquerEnvoye();
            } else {
                envoi.marquerEchec(resultat.message(), MAX_TENTATIVES);
            }
        }
        envois.save(envoi);
    }

    private static Map<String, String> withFallback(Map<String, String> variables,
                                                    Alerte alerte) {
        Map<String, String> values = new java.util.HashMap<>(variables);
        values.putIfAbsent("titre", alerte.getTitre());
        values.putIfAbsent("message", alerte.getMessage());
        if (alerte.getParcelId() != null) {
            values.putIfAbsent("parcelle", alerte.getParcelId().toString());
        }
        return values;
    }

    private static int countSent(List<Envoi> journal) {
        return (int) journal.stream().filter(e -> e.getStatut() == StatutEnvoi.ENVOYE).count();
    }

    private static int failed(List<Envoi> journal) {
        return (int) journal.stream()
                .filter(e -> e.getStatut() == StatutEnvoi.ECHEC
                        || e.getStatut() == StatutEnvoi.ABANDONNE)
                .count();
    }

    /** Resultat d'une notification : alerte tracee et envois associes. */
    public record NotificationResult(AlertView alert, List<SendView> sends) {
    }
}
