package ma.olivesmart.auth.application;

import io.jsonwebtoken.Jwts;
import ma.olivesmart.auth.config.AuthProperties;
import ma.olivesmart.auth.domain.Role;
import ma.olivesmart.auth.domain.UserAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Emission et verification des jetons JWT RS256.
 *
 * <p>La cle privee ne quitte jamais ce service. Les autres composants valident
 * les jetons en recuperant la cle publique via {@code /.well-known/jwks.json},
 * ce qui evite tout secret partage.</p>
 */
@Service
public class JwtIssuer {

    private static final Logger log = LoggerFactory.getLogger(JwtIssuer.class);

    private final AuthProperties properties;
    private final PrivateKey privateKey;
    private final PublicKey publicKey;

    public JwtIssuer(AuthProperties properties) {
        this.properties = properties;
        KeyPair pair = loadOrGenerate();
        this.privateKey = pair.getPrivate();
        this.publicKey = pair.getPublic();
    }

    private KeyPair loadOrGenerate() {
        String path = properties.privateKeyPath();
        if (path != null && !path.isBlank() && Files.exists(Path.of(path))) {
            try (InputStream in = Files.newInputStream(Path.of(path))) {
                String pem = new String(in.readAllBytes())
                        .replace("-----BEGIN PRIVATE KEY-----", "")
                        .replace("-----END PRIVATE KEY-----", "")
                        .replaceAll("\\s", "");
                byte[] der = Base64.getDecoder().decode(pem);
                PrivateKey key = KeyFactory.getInstance("RSA")
                        .generatePrivate(new PKCS8EncodedKeySpec(der));
                log.info("Cle privee RSA chargee depuis {}", path);
                // La cle publique est derivee : en pratique un fichier distinct la fournit.
                return new KeyPair(derivePublic(key), key);
            } catch (Exception ex) {
                log.warn("Cle privee illisible ({}), generation d'une paire ephemere", ex.getMessage());
            }
        }
        return generateEphemeral();
    }

    private KeyPair generateEphemeral() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            log.warn("Paire de cles RSA ephemere generee : les jetons seront invalides au redemarrage. "
                    + "Definir olivesmart.auth.private-key-path pour un environnement partage.");
            return pair;
        } catch (Exception ex) {
            throw new IllegalStateException("Impossible de generer la paire de cles RSA", ex);
        }
    }

    private PublicKey derivePublic(PrivateKey privateKey) throws Exception {
        java.security.interfaces.RSAPrivateCrtKey crt = (java.security.interfaces.RSAPrivateCrtKey) privateKey;
        return KeyFactory.getInstance("RSA").generatePublic(
                new java.security.spec.RSAPublicKeySpec(crt.getModulus(), crt.getPublicExponent()));
    }

    public String issueAccessToken(UserAccount user) {
        Instant now = Instant.now();
        List<String> roles = user.getRoles().stream().map(Role::authority).sorted().toList();
        return Jwts.builder()
                .header().keyId(properties.keyId()).and()
                .issuer(properties.issuer())
                .subject(user.getId().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(properties.accessTtl())))
                .claim("email", user.getEmail())
                .claim("name", user.getFullName())
                .claim("roles", roles)
                .claim("typ", "access")
                .signWith(privateKey, Jwts.SIG.RS256)
                .compact();
    }

    public String issueRefreshToken(UserAccount user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .header().keyId(properties.keyId()).and()
                .issuer(properties.issuer())
                .subject(user.getId().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(properties.refreshTtl())))
                .claim("typ", "refresh")
                .signWith(privateKey, Jwts.SIG.RS256)
                .compact();
    }

    /** JWKS au format RFC 7517, consomme par la passerelle et les services. */
    public Map<String, Object> jwks() {
        RSAPublicKey rsa = (RSAPublicKey) publicKey;
        Map<String, Object> key = new LinkedHashMap<>();
        key.put("kty", "RSA");
        key.put("use", "sig");
        key.put("alg", "RS256");
        key.put("kid", properties.keyId());
        key.put("n", toBase64Url(rsa.getModulus().toByteArray()));
        key.put("e", toBase64Url(rsa.getPublicExponent().toByteArray()));
        return Map.of("keys", List.of(key));
    }

    private static String toBase64Url(byte[] value) {
        // Retire l'octet de signe eventuellement prefixe par BigInteger.
        int offset = value.length > 1 && value[0] == 0 ? 1 : 0;
        byte[] trimmed = offset == 0 ? value : java.util.Arrays.copyOfRange(value, offset, value.length);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(trimmed);
    }

    public long accessTtlSeconds() {
        return properties.accessTtl().toSeconds();
    }

    /** Cle publique servant a verifier nos propres jetons (rafraichissement). */
    public PublicKey publicKeyForVerification() {
        return publicKey;
    }
}
