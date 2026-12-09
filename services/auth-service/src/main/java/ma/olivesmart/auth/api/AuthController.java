package ma.olivesmart.auth.api;

import jakarta.validation.Valid;
import ma.olivesmart.auth.application.AuthService;
import ma.olivesmart.auth.application.JwtIssuer;
import ma.olivesmart.auth.domain.Role;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final JwtIssuer jwtIssuer;

    public AuthController(AuthService authService, JwtIssuer jwtIssuer) {
        this.authService = authService;
        this.jwtIssuer = jwtIssuer;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthDtos.TokenResponse> register(@Valid @RequestBody AuthDtos.RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    public AuthDtos.TokenResponse login(@Valid @RequestBody AuthDtos.LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/refresh")
    public AuthDtos.TokenResponse refresh(@Valid @RequestBody AuthDtos.RefreshRequest request) {
        return authService.refresh(request);
    }

    @GetMapping("/users/{id}")
    public AuthDtos.UserView user(@PathVariable UUID id) {
        return authService.find(id);
    }

    @PostMapping("/users/{id}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public AuthDtos.UserView changeRoles(@PathVariable UUID id,
                                         @Valid @RequestBody AuthDtos.ChangeRolesRequest request) {
        return authService.changeRoles(id, request.roles());
    }

    /** Cles publiques RSA au format JWK Set (RFC 7517). */
    @GetMapping("/.well-known/jwks.json")
    public Map<String, Object> jwks() {
        return jwtIssuer.jwks();
    }

    /** Liste des roles disponibles, utile aux interfaces d'administration. */
    @GetMapping("/roles")
    public Role[] roles() {
        return Role.values();
    }
}
