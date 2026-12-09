package ma.olivesmart.auth.application;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import ma.olivesmart.auth.api.AuthDtos;
import ma.olivesmart.auth.domain.Role;
import ma.olivesmart.auth.domain.UserAccount;
import ma.olivesmart.auth.infrastructure.UserRepository;
import ma.olivesmart.common.domain.exception.DomainException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/** Cas d'usage d'authentification : inscription, connexion, rafraichissement, roles. */
@Service
public class AuthService {

    private final UserRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final JwtIssuer jwtIssuer;

    public AuthService(UserRepository repository, PasswordEncoder passwordEncoder, JwtIssuer jwtIssuer) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.jwtIssuer = jwtIssuer;
    }

    @Transactional
    public AuthDtos.TokenResponse register(AuthDtos.RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (repository.existsByEmailIgnoreCase(email)) {
            throw new DomainException("AUTH_EMAIL_ALREADY_USED", "Un compte existe deja pour " + email);
        }
        UserAccount user = new UserAccount(
                UUID.randomUUID(),
                email,
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                EnumSet.copyOf(request.roles()));
        repository.save(user);
        return issue(user);
    }

    @Transactional(readOnly = true)
    public AuthDtos.TokenResponse login(AuthDtos.LoginRequest request) {
        UserAccount user = repository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new DomainException("AUTH_BAD_CREDENTIALS", "Identifiants invalides"));
        if (!user.isEnabled() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new DomainException("AUTH_BAD_CREDENTIALS", "Identifiants invalides");
        }
        return issue(user);
    }

    @Transactional(readOnly = true)
    public AuthDtos.TokenResponse refresh(AuthDtos.RefreshRequest request) {
        Claims claims;
        try {
            claims = Jwts.parser()
                    .verifyWith(jwtIssuer.publicKeyForVerification())
                    .build()
                    .parseSignedClaims(request.refreshToken())
                    .getPayload();
        } catch (Exception ex) {
            throw new DomainException("AUTH_INVALID_REFRESH", "Jeton de rafraichissement invalide ou expire");
        }
        if (!"refresh".equals(claims.get("typ", String.class))) {
            throw new DomainException("AUTH_INVALID_REFRESH", "Ce jeton n'est pas un jeton de rafraichissement");
        }
        UUID userId = UUID.fromString(claims.getSubject());
        UserAccount user = repository.findById(userId)
                .filter(UserAccount::isEnabled)
                .orElseThrow(() -> new DomainException("AUTH_USER_DISABLED", "Compte introuvable ou desactive"));
        return issue(user);
    }

    @Transactional
    public AuthDtos.UserView changeRoles(UUID userId, Set<Role> roles) {
        UserAccount user = repository.findById(userId)
                .orElseThrow(() -> new DomainException("AUTH_USER_NOT_FOUND", "Utilisateur inconnu : " + userId));
        user.changeRoles(roles);
        return toView(user);
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserView find(UUID userId) {
        return repository.findById(userId)
                .map(AuthService::toView)
                .orElseThrow(() -> new DomainException("AUTH_USER_NOT_FOUND", "Utilisateur inconnu : " + userId));
    }

    private AuthDtos.TokenResponse issue(UserAccount user) {
        return new AuthDtos.TokenResponse(
                jwtIssuer.issueAccessToken(user),
                jwtIssuer.issueRefreshToken(user),
                "Bearer",
                jwtIssuer.accessTtlSeconds(),
                toView(user));
    }

    private static AuthDtos.UserView toView(UserAccount user) {
        return new AuthDtos.UserView(user.getId(), user.getEmail(), user.getFullName(),
                user.getRoles(), user.isEnabled());
    }
}
