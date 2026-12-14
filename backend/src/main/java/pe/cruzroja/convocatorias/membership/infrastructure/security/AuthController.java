package pe.cruzroja.convocatorias.membership.infrastructure.security;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthenticationManager authenticationManager;
    private final AccessTokens tokens;

    public AuthController(AuthenticationManager authenticationManager, AccessTokens tokens) {
        this.authenticationManager = authenticationManager;
        this.tokens = tokens;
    }

    public record LoginRequest(
            @Email @NotBlank String email,
            @NotBlank @Schema(format = "password", accessMode = Schema.AccessMode.WRITE_ONLY)
                    String password) {}

    public record SessionResponse(
            String id, String name, String email, String role, boolean graduated) {}

    public record LoginResponse(
            String accessToken, String tokenType, long expiresIn, SessionResponse user) {}

    @PostMapping("/login")
    @Operation(
            summary = "Iniciar sesión y obtener un JWT",
            description =
                    "Público. Devuelve accessToken, tokenType, expiresIn y user; no crea sesión ni requiere CSRF.")
    ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        var authentication =
                authenticationManager.authenticate(
                        UsernamePasswordAuthenticationToken.unauthenticated(
                                request.email(), request.password()));
        var user = (AuthenticatedUser) authentication.getPrincipal();
        var token = tokens.issue(user);
        return ResponseEntity.ok()
                .header("Cache-Control", "no-store")
                .header("Pragma", "no-cache")
                .body(
                        new LoginResponse(
                                token.value(), "Bearer", token.expiresIn(), toResponse(user)));
    }

    @GetMapping("/me")
    @Operation(
            summary = "Consultar la cuenta autenticada",
            description =
                    "Requiere Bearer; devuelve los datos y permisos actuales, sin contraseña.")
    SessionResponse me() {
        return toResponse(
                (AuthenticatedUser)
                        SecurityContextHolder.getContext().getAuthentication().getPrincipal());
    }

    @PostMapping("/logout")
    @Operation(
            summary = "Cerrar acceso en el cliente",
            description =
                    "El cliente debe descartar el token. No revoca copias emitidas; siguen válidas hasta su vencimiento.")
    Map<String, String> logout() {
        SecurityContextHolder.clearContext();
        return Map.of(
                "mensaje", "Elimine el token del cliente. El token emitido vence al expirar.");
    }

    private SessionResponse toResponse(AuthenticatedUser user) {
        return new SessionResponse(
                user.id().toString(), user.name(), user.email(), user.role(), user.graduated());
    }
}
