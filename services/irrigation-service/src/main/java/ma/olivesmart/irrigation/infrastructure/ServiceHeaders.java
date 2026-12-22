package ma.olivesmart.irrigation.infrastructure;

import org.springframework.web.reactive.function.client.WebClient;

import ma.olivesmart.common.web.security.GatewayHeaderAuthenticationFilter;
import ma.olivesmart.irrigation.config.IrrigationProperties;

/**
 * Ajoute l'identite de service aux appels sortants.
 *
 * <p>Les services internes ne revalident pas de jeton : ils reconstituent le
 * contexte de securite a partir de {@code X-User-Id} et {@code X-User-Roles}.
 * Un appel sans ces en-tetes est rejete en 403, ce qui rendait toute la chaine
 * silencieusement degradee.</p>
 */
public final class ServiceHeaders {

    private ServiceHeaders() {
    }

    /** Prepare une requete portant l'identite de service configuree. */
    public static WebClient.RequestHeadersSpec<?> withServiceIdentity(
            WebClient.RequestHeadersSpec<?> request, IrrigationProperties properties) {
        return request
                .header(GatewayHeaderAuthenticationFilter.USER_ID_HEADER, properties.getServiceUserId())
                .header(GatewayHeaderAuthenticationFilter.ROLES_HEADER, properties.getServiceRoles());
    }
}
