package pe.cruzroja.convocatorias.operations.web;

import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;
import pe.cruzroja.convocatorias.operations.application.EnrollmentUseCases;
import pe.cruzroja.convocatorias.operations.application.EnrollmentUseCases.Assignment;
import pe.cruzroja.convocatorias.operations.application.EnrollmentUseCases.EnrollmentRequest;

@RestController
@RequestMapping("/api/v1/callouts/{id}")
public class EnrollmentController {
    private final EnrollmentUseCases useCases;

    public EnrollmentController(EnrollmentUseCases useCases) {
        this.useCases = useCases;
    }

    @PostMapping("/enrollments")
    @Operation(
            summary = "Inscribirme en una convocatoria",
            description = "Valida requisitos, habilitación, cupos y cruces de horario.")
    public void enroll(@PathVariable UUID id, @RequestBody EnrollmentRequest request) {
        useCases.enroll(id, request);
    }

    @PostMapping("/assignments")
    @Operation(
            summary = "Asignar directamente un voluntario",
            description = "Solo jefatura; requiere verificar los requisitos.")
    public void assign(@PathVariable UUID id, @RequestBody Assignment request) {
        useCases.assign(id, request);
    }

    @GetMapping("/assignment-candidates")
    @Operation(summary = "Consultar candidatos para asignación directa")
    public List<Map<String, Object>> candidates(
            @PathVariable UUID id, @RequestParam String position) {
        return useCases.candidates(id, position);
    }
}
