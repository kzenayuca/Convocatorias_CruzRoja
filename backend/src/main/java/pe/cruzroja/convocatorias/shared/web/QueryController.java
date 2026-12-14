package pe.cruzroja.convocatorias.shared.web;

import io.swagger.v3.oas.annotations.Operation;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class QueryController {
    @GetMapping("/api/v1/health")
    @Operation(
            summary = "Comprobar disponibilidad de la API",
            description = "Público. No comprueba por sí solo la disponibilidad de PostgreSQL.")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }
}
