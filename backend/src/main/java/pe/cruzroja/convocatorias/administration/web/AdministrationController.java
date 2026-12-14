package pe.cruzroja.convocatorias.administration.web;

import io.swagger.v3.oas.annotations.Operation;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
import pe.cruzroja.convocatorias.administration.application.AdministrationUseCases;
import pe.cruzroja.convocatorias.administration.domain.HourTargets;

@RestController
@RequestMapping("/api/v1/administration")
public class AdministrationController {
    private final AdministrationUseCases useCases;

    public AdministrationController(AdministrationUseCases useCases) {
        this.useCases = useCases;
    }

    @GetMapping
    @Operation(
            summary = "Consultar metas institucionales",
            description = "Solo jefatura. Devuelve training_hours, graduate_hours y updated_at.")
    public Map<String, Object> settings() {
        return useCases.settings();
    }

    @PutMapping
    @Operation(
            summary = "Actualizar metas institucionales",
            description =
                    "Solo jefatura. Ambas metas son obligatorias, entre 0.01 y 100000 y con hasta dos decimales. Responde 200 sin cuerpo.")
    public void update(@RequestBody HourTargets targets) {
        useCases.update(targets);
    }
}
