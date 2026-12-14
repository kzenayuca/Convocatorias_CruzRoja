package pe.cruzroja.convocatorias.operations.web;

import io.swagger.v3.oas.annotations.Operation;
import java.io.IOException;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.*;
import pe.cruzroja.convocatorias.operations.application.ReplacementUseCases;
import pe.cruzroja.convocatorias.operations.application.ReplacementUseCases.*;

@RestController
@RequestMapping("/api/v1")
public class JustificationsController {
    private final ReplacementUseCases useCases;

    public JustificationsController(ReplacementUseCases useCases) {
        this.useCases = useCases;
    }

    @PostMapping(value = "/enrollments/{id}/cancel-request", consumes = "application/json")
    @Operation(
            summary = "Solicitar cancelación o reemplazo",
            description =
                    "Acepta JSON o formulario multipart con evidencia JPG/PNG opcional de máximo 10 MB.")
    public Map<String, UUID> submit(@PathVariable UUID id, @RequestBody Request r) {
        return useCases.submit(id, r, null);
    }

    @PostMapping(value = "/enrollments/{id}/cancel-request", consumes = "multipart/form-data")
    @Operation(
            summary = "Solicitar cancelación o reemplazo",
            description =
                    "Acepta JSON o formulario multipart con evidencia JPG/PNG opcional de máximo 10 MB.")
    public Map<String, UUID> submitFile(
            @PathVariable UUID id,
            @RequestParam String reason,
            @RequestParam(required = false) String proposedReplacementName,
            @RequestParam(required = false) MultipartFile file)
            throws IOException {
        return useCases.submit(
                id, new Request(reason, proposedReplacementName), bytes(file).orElse(null));
    }

    @GetMapping("/justifications/{id}")
    @Operation(summary = "Consultar una justificación visible para mi cuenta")
    public Map<String, Object> detail(@PathVariable UUID id) {
        return useCases.detail(id);
    }

    @GetMapping("/justifications/{id}/replacement-candidates")
    @Operation(summary = "Consultar candidatos a reemplazo")
    public List<Map<String, Object>> candidates(@PathVariable UUID id) {
        return useCases.candidates(id);
    }

    @PostMapping("/justifications/{id}/replacement-resolution")
    @Operation(summary = "Resolver una solicitud de reemplazo")
    public void resolve(@PathVariable UUID id, @RequestBody Resolution r) {
        useCases.resolve(id, r);
    }

    @GetMapping("/justifications/{id}/evidence")
    @Operation(summary = "Obtener evidencia privada de una justificación")
    public ResponseEntity<byte[]> evidence(@PathVariable UUID id) {
        var file = useCases.evidence(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.type()))
                .header("Cache-Control", "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .header(
                        "Content-Disposition",
                        "inline; filename=\"evidencia"
                                + (file.type().equals("image/png") ? ".png" : ".jpg")
                                + "\"")
                .body(file.bytes());
    }

    static Optional<byte[]> bytes(MultipartFile file) throws IOException {
        if (file == null) return Optional.empty();
        if (file.getSize() > 10L * 1024 * 1024)
            throw new MaxUploadSizeExceededException(10L * 1024 * 1024);
        return Optional.of(file.getBytes());
    }
}
