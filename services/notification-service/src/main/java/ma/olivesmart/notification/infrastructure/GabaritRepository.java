package ma.olivesmart.notification.infrastructure;

import java.util.Optional;
import java.util.UUID;

import ma.olivesmart.notification.domain.Canal;
import ma.olivesmart.notification.domain.Gabarit;

import org.springframework.data.jpa.repository.JpaRepository;

/** Gabarits de message par code et canal. */
public interface GabaritRepository extends JpaRepository<Gabarit, UUID> {

    Optional<Gabarit> findByCodeAndCanal(String code, Canal canal);
}
