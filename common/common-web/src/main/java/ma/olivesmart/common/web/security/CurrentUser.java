package ma.olivesmart.common.web.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

/** Acces a l'identite de l'appelant, telle que transmise par la passerelle. */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static UUID idOrNull(HttpServletRequest request) {
        String header = request.getHeader(GatewayHeaderAuthenticationFilter.USER_ID_HEADER);
        return (header == null || header.isBlank()) ? null : UUID.fromString(header.trim());
    }

    public static UUID requireId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) {
            throw new IllegalStateException("Aucun utilisateur authentifie");
        }
        return UUID.fromString(auth.getName());
    }

    public static boolean hasRole(String role) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(("ROLE_" + role)::equals);
    }
}
