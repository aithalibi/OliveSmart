package ma.olivesmart.farm.application;

import ma.olivesmart.common.domain.exception.DomainException;
import ma.olivesmart.common.web.security.CurrentUser;

import java.util.UUID;

/**
 * Regles d'acces aux donnees du service farm.
 *
 * <p>L'exploitant ne voit que ses propres exploitations ; l'administrateur et
 * les services internes voient tout. L'agronome accede aux parcelles qui lui
 * sont affectees.</p>
 */
final class AccessGuard {

    private AccessGuard() {
    }

    static boolean isAdmin() {
        return CurrentUser.hasRole("ADMIN");
    }

    static boolean isService() {
        return CurrentUser.hasRole("SERVICE");
    }

    static boolean isAgronome() {
        return CurrentUser.hasRole("AGRONOME");
    }

    static boolean canManage(UUID ownerId) {
        return isAdmin() || isService() || ownerId.equals(CurrentUser.requireId());
    }

    /** Lecture : le proprietaire, l'admin, les services et l'agronome (via affectation). */
    static boolean canRead(UUID ownerId) {
        return canManage(ownerId) || isAgronome();
    }

    static void requireRead(UUID ownerId) {
        if (!canRead(ownerId)) {
            throw new DomainException("FARM_FORBIDDEN",
                    "Exploitation non accessible a cet utilisateur");
        }
    }

    static void requireManagement(UUID ownerId) {
        if (!canManage(ownerId)) {
            throw new DomainException("FARM_FORBIDDEN",
                    "Seul le proprietaire de l'exploitation (ou un administrateur) peut agir");
        }
    }
}
