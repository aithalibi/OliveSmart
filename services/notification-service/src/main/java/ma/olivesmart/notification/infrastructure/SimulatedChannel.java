package ma.olivesmart.notification.infrastructure;

import ma.olivesmart.notification.domain.Canal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Passerelle de demonstration pour le profil local : les messages sont
 * journalises au lieu d'etre transmis a un fournisseur. Une implementation de
 * production implemente le meme contrat pour chaque canal.
 */
public final class SimulatedChannel implements NotificationChannel {

    private static final Logger log = LoggerFactory.getLogger(SimulatedChannel.class);

    private final Canal canal;

    public SimulatedChannel(Canal canal) {
        this.canal = canal;
    }

    @Override
    public Canal canal() {
        return canal;
    }

    @Override
    public Resultat envoyer(String destinataire, String sujet, String corps) {
        log.info("[{}] -> {} | {} | {}", canal, destinataire, sujet, corps);
        return Resultat.ok();
    }
}
