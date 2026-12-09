package ma.olivesmart.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Regles d'acces de la passerelle.
 *
 * @param publicPaths  chemins accessibles sans jeton (authentification, documentation, sante)
 * @param jwksUri      adresse des cles publiques RSA exposees par auth-service
 */
@ConfigurationProperties(prefix = "olivesmart.gateway")
public record GatewaySecurityProperties(List<String> publicPaths, String jwksUri) {

    public GatewaySecurityProperties {
        publicPaths = publicPaths == null ? List.of() : List.copyOf(publicPaths);
    }
}
