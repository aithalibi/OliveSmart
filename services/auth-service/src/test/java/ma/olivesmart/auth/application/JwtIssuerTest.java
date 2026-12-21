package ma.olivesmart.auth.application;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import ma.olivesmart.auth.config.AuthProperties;
import ma.olivesmart.auth.domain.Role;
import ma.olivesmart.auth.domain.UserAccount;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class JwtIssuerTest {

    private static final AuthProperties PROPS = new AuthProperties(
            "olivesmart-auth", Duration.ofMinutes(30), Duration.ofDays(7), "kid-1", "");

    private final JwtIssuer issuer = new JwtIssuer(PROPS);

    private static UserAccount user() {
        return new UserAccount(UUID.randomUUID(), "agronome@olivesmart.ma", "hash", "A. Agronome",
                EnumSet.of(Role.AGRONOME, Role.EXPLOITANT));
    }

    @Test
    @DisplayName("le jeton d'acces porte l'identite et les autorites prefixees")
    void accessTokenCarriesIdentityAndRoles() {
        UserAccount user = user();
        String token = issuer.issueAccessToken(user);

        Claims claims = Jwts.parser()
                .verifyWith(issuer.publicKeyForVerification())
                .build()
                .parseSignedClaims(token)
                .getPayload();

        assertThat(claims.getSubject()).isEqualTo(user.getId().toString());
        assertThat(claims.getIssuer()).isEqualTo("olivesmart-auth");
        assertThat(claims.get("email", String.class)).isEqualTo("agronome@olivesmart.ma");
        assertThat(claims.get("roles", List.class)).containsExactly("ROLE_AGRONOME", "ROLE_EXPLOITANT");
        assertThat(claims.get("typ", String.class)).isEqualTo("access");
    }

    @Test
    @DisplayName("un jeton altere est rejete")
    void tamperedTokenRejected() {
        String token = issuer.issueAccessToken(user());
        String tampered = token.substring(0, token.length() - 3) + "abc";

        Throwable thrown = catchThrowable(() -> Jwts.parser()
                .verifyWith(issuer.publicKeyForVerification())
                .build()
                .parseSignedClaims(tampered));

        assertThat(thrown).isNotNull();
    }

    @Test
    @DisplayName("le JWKS expose une cle RSA exploitable avec les champs attendus")
    void jwksExposesRsaKey() {
        Map<String, Object> jwks = issuer.jwks();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> keys = (List<Map<String, Object>>) jwks.get("keys");

        assertThat(keys).hasSize(1);
        assertThat(keys.get(0)).containsEntry("kty", "RSA")
                .containsEntry("alg", "RS256")
                .containsEntry("use", "sig")
                .containsEntry("kid", "kid-1");
        assertThat(keys.get(0).get("n")).asString().isNotBlank();
        assertThat(keys.get(0).get("e")).asString().isNotBlank();
    }

    @Test
    @DisplayName("le jeton de rafraichissement est identifie par son type et ne porte pas de roles")
    void refreshTokenTyped() {
        String token = issuer.issueRefreshToken(user());
        Claims claims = Jwts.parser()
                .verifyWith(issuer.publicKeyForVerification())
                .build()
                .parseSignedClaims(token)
                .getPayload();

        assertThat(claims.get("typ", String.class)).isEqualTo("refresh");
        assertThat(claims.get("roles", List.class)).isNull();
    }
}
