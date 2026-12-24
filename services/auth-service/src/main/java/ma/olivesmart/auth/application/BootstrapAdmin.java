package ma.olivesmart.auth.application;

import ma.olivesmart.auth.domain.Role;
import ma.olivesmart.auth.domain.UserAccount;
import ma.olivesmart.auth.infrastructure.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.Locale;
import java.util.UUID;

/**
 * Cree le compte administrateur initial lorsqu'aucun n'existe encore.
 *
 * <p>L'auto-inscription n'attribue que {@code EXPLOITANT} : sans ce compte
 * d'amorcage, personne ne pourrait jamais atteindre les fonctions
 * d'administration. Le compte n'est cree que si le mot de passe est fourni
 * et qu'aucun ADMIN n'est present.</p>
 */
@Component
public class BootstrapAdmin implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdmin.class);

    private static final int MIN_PASSWORD_LENGTH = 10;

    private final UserRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;
    private final String fullName;

    public BootstrapAdmin(UserRepository repository, PasswordEncoder passwordEncoder,
                          @Value("${olivesmart.auth.bootstrap-admin.email:}") String email,
                          @Value("${olivesmart.auth.bootstrap-admin.password:}") String password,
                          @Value("${olivesmart.auth.bootstrap-admin.full-name:Administrateur OliveSmart}") String fullName) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.email = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        this.password = password == null ? "" : password;
        this.fullName = fullName;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email.isEmpty() || password.isEmpty()) {
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            log.warn("Compte administrateur non cree : le mot de passe doit contenir au moins {} caracteres",
                    MIN_PASSWORD_LENGTH);
            return;
        }
        if (repository.existsByEmailIgnoreCase(email)) {
            return;
        }
        if (repository.existsByRolesContaining(Role.ADMIN)) {
            return;
        }
        repository.save(new UserAccount(UUID.randomUUID(), email, passwordEncoder.encode(password),
                fullName, EnumSet.of(Role.ADMIN, Role.EXPLOITANT)));
        log.info("Compte administrateur initial cree : {}", email);
    }
}
