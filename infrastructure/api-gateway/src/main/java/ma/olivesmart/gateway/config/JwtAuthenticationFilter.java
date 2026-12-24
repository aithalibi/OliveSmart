package ma.olivesmart.gateway.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Validation des jetons a l'entree de la plateforme.
 *
 * <p>La passerelle verifie la signature RS256 avec les cles publiques publiees par
 * auth-service, puis transmet l'identite aux services internes via des en-tetes
 * {@code X-User-Id} et {@code X-User-Roles}. Les services font confiance a ces
 * en-tetes car seul le reseau interne les produit.</p>
 *
 * <p>Les en-tetes {@code X-User-*} recus du client sont systematiquement retires
 * avant d'etre reecrits : sans ce nettoyage, un appelant pourrait forger une
 * identite et usurper un autre compte.</p>
 */
@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final AntPathMatcher MATCHER = new AntPathMatcher();
    private static final Duration JWKS_TTL = Duration.ofMinutes(10);
    private static final String USER_ID_HEADER = "X-User-Id";
    private static final String USER_ROLES_HEADER = "X-User-Roles";

    private final GatewaySecurityProperties properties;
    private final WebClient webClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private volatile Map<String, PublicKey> keyCache = Map.of();
    private volatile Instant keyCacheExpiry = Instant.EPOCH;

    public JwtAuthenticationFilter(GatewaySecurityProperties properties, WebClient.Builder builder) {
        this.properties = properties;
        this.webClient = builder.build();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        ServerWebExchange sanitized = stripIdentityHeaders(exchange);
        if (isPublic(path)) {
            return chain.filter(sanitized);
        }

        String header = sanitized.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith("Bearer ")) {
            return unauthorized(sanitized, "Jeton d'authentification absent");
        }

        return resolveKeys()
                .flatMap(keys -> authenticate(sanitized, chain, header.substring(7), keys))
                .onErrorResume(ex -> {
                    log.debug("Echec de validation du jeton", ex);
                    return unauthorized(sanitized, "Jeton invalide ou expire");
                });
    }

    /** Retire toute identite presentee par le client avant l'ajout de la verifiee. */
    private ServerWebExchange stripIdentityHeaders(ServerWebExchange exchange) {
        if (!exchange.getRequest().getHeaders().containsKey(USER_ID_HEADER)
                && !exchange.getRequest().getHeaders().containsKey(USER_ROLES_HEADER)) {
            return exchange;
        }
        ServerHttpRequest stripped = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(USER_ID_HEADER);
                    headers.remove(USER_ROLES_HEADER);
                })
                .build();
        return exchange.mutate().request(stripped).build();
    }

    private Mono<Void> authenticate(ServerWebExchange exchange, GatewayFilterChain chain,
                                    String token, Map<String, PublicKey> keys) {
        Claims claims = Jwts.parser()
                .verifyWith(keys.get("default"))
                .build()
                .parseSignedClaims(token)
                .getPayload();

        @SuppressWarnings("unchecked")
        List<String> roles = claims.get("roles", List.class);

        ServerHttpRequest mutated = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(USER_ID_HEADER);
                    headers.remove(USER_ROLES_HEADER);
                    headers.set(USER_ID_HEADER, claims.getSubject());
                    headers.set(USER_ROLES_HEADER, roles == null ? "" : String.join(",", roles));
                })
                .build();

        return chain.filter(exchange.mutate().request(mutated).build());
    }

    private Mono<Map<String, PublicKey>> resolveKeys() {
        if (Instant.now().isBefore(keyCacheExpiry) && !keyCache.isEmpty()) {
            return Mono.just(keyCache);
        }
        return webClient.get()
                .uri(properties.jwksUri())
                .retrieve()
                .bodyToMono(JsonNode.class)
                .map(this::parseJwks)
                .doOnNext(parsed -> {
                    keyCache = parsed;
                    keyCacheExpiry = Instant.now().plus(JWKS_TTL);
                });
    }

    private Map<String, PublicKey> parseJwks(JsonNode jwks) {
        JsonNode keys = jwks.get("keys");
        if (keys == null || !keys.isArray() || keys.isEmpty()) {
            throw new IllegalStateException("JWKS vide");
        }
        JsonNode rsa = keys.get(0);
        try {
            BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode(rsa.get("n").asText()));
            BigInteger exponent = new BigInteger(1, Base64.getUrlDecoder().decode(rsa.get("e").asText()));
            PublicKey key = KeyFactory.getInstance("RSA")
                    .generatePublic(new RSAPublicKeySpec(modulus, exponent));
            return Map.of("default", key);
        } catch (Exception ex) {
            throw new IllegalStateException("Cle JWKS illisible", ex);
        }
    }

    private boolean isPublic(String path) {
        return properties.publicPaths().stream().anyMatch(p -> MATCHER.match(p, path));
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String message) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        String body = "{\"type\":\"https://olivesmart.ma/errors/unauthorized\","
                + "\"title\":\"Authentification requise\","
                + "\"status\":401,"
                + "\"code\":\"UNAUTHORIZED\","
                + "\"detail\":\"" + message.replace("\"", "'") + "\"}";
        byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return exchange.getResponse().writeWith(
                Mono.just(exchange.getResponse().bufferFactory().wrap(bytes)));
    }

    @Override
    public int getOrder() {
        return -100;
    }
}
