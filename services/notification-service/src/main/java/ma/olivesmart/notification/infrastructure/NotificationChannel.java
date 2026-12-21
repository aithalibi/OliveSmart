package ma.olivesmart.notification.infrastructure;

import ma.olivesmart.notification.domain.Canal;

/**
 * Passerelle d'envoi. Une implementation par canal ; aucune ne doit lever
 * d'exception : l'echec est retourne pour rester tracable dans l'historique.
 */
public interface NotificationChannel {

    Canal canal();

    /**
     * Envoie un message.
     *
     * @param destinataire adresse e-mail, numero de telephone ou identifiant WhatsApp
     * @param sujet        sujet du message, peut etre null sur SMS
     * @param corps        corps du message
     * @return resultat de l'envoi
     */
    Resultat envoyer(String destinataire, String sujet, String corps);

    /** Issue d'une tentative d'envoi. */
    record Resultat(boolean succes, String message) {

        public static Resultat ok() {
            return new Resultat(true, "envoye");
        }

        public static Resultat erreur(String message) {
            return new Resultat(false, message);
        }
    }
}
