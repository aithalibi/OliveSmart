package ma.olivesmart.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Parametres d'emission des jetons.
 *
 * @param issuer      valeur du claim {@code iss}
 * @param accessTtl   duree de vie d'un jeton d'acces
 * @param refreshTtl  duree de vie d'un jeton de rafraichissement
 * @param keyId       identifiant de cle expose dans l'en-tete JWT et le JWKS
 * @param privateKeyPath chemin de la cle privee PEM (developpement) ; en production,
 *                    la cle provient d'un coffre et ce chemin reste vide
 */
@ConfigurationProperties(prefix = "olivesmart.auth")
public record AuthProperties(
        String issuer,
        Duration accessTtl,
        Duration refreshTtl,
        String keyId,
        String privateKeyPath
) {
}
