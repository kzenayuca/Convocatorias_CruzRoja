package pe.cruzroja.convocatorias.membership.web;

import io.swagger.v3.oas.annotations.Operation;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import pe.cruzroja.convocatorias.membership.application.*;
import pe.cruzroja.convocatorias.membership.application.AccountsUseCases.*;

@RestController
@RequestMapping("/api/v1")
public class AccountsController {
    private final AccountsUseCases useCases;

    public AccountsController(AccountsUseCases useCases) {
        this.useCases = useCases;
    }

    @PostMapping("/auth/register")
    @Operation(
            summary = "Solicitar una cuenta",
            description =
                    "Público. La solicitud queda pendiente de revisión; no emite JWT ni activa la cuenta.")
    public RegistrationReceipt register(@RequestBody Registration r) {
        return useCases.register(r);
    }

    @GetMapping("/profile")
    @Operation(summary = "Consultar mi perfil")
    public VolunteerProfile profile() {
        return useCases.profile();
    }

    @PutMapping("/profile/phone")
    @Operation(
            summary = "Actualizar mi teléfono",
            description =
                    "Respuesta 200 sin cuerpo; consultar GET /profile para verificar el cambio.")
    public void phone(@RequestBody Phone r) {
        useCases.phone(r);
    }

    @PostMapping("/profile/changes")
    @Operation(summary = "Solicitar cambios de datos personales")
    public void change(@RequestBody Profile r) {
        useCases.change(r);
    }

    @GetMapping("/profile/changes")
    @Operation(summary = "Consultar mis solicitudes de cambio")
    public List<ProfileChangeRequest> profileRequests() {
        return useCases.profileRequests();
    }

    @GetMapping("/profile-requests/{id}")
    @Operation(summary = "Consultar una solicitud de cambio")
    public ProfileChangeRequest profileRequest(@PathVariable UUID id) {
        return useCases.profileRequest(id);
    }

    @GetMapping("/users")
    @Operation(
            summary = "Consultar cuentas",
            description = "Solo jefatura puede consultar los datos personales de las cuentas.")
    public List<VolunteerProfile> users() {
        return useCases.users();
    }

    @GetMapping("/users/{id}/graduation-progress")
    @Operation(summary = "Consultar progreso de graduación de una cuenta")
    public pe.cruzroja.convocatorias.shared.application.GraduationEligibility.Assessment graduation(
            @PathVariable UUID id) {
        return useCases.graduationProgress(id);
    }

    @GetMapping("/users/changes")
    @Operation(summary = "Consultar cambios de perfil pendientes")
    public List<PendingProfileChange> changes() {
        return useCases.changes();
    }

    @PostMapping("/users/{id}/changes")
    @Operation(summary = "Resolver una solicitud de cambio de perfil")
    public void resolveProfile(@PathVariable UUID id, @RequestBody Decision r) {
        useCases.resolveProfile(id, r);
    }

    @PutMapping("/users/{id}")
    @Operation(summary = "Revisar estado y habilitaciones de una cuenta")
    public void review(@PathVariable UUID id, @RequestBody Review r) {
        useCases.review(id, r);
    }
}
