package pe.cruzroja.convocatorias.communications.web;

import io.swagger.v3.oas.annotations.Operation;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import pe.cruzroja.convocatorias.communications.application.NoticesUseCases;
import pe.cruzroja.convocatorias.communications.domain.Announcement;

@RestController
@RequestMapping("/api/v1")
public class NoticesController {
    private final NoticesUseCases useCases;

    public NoticesController(NoticesUseCases useCases) {
        this.useCases = useCases;
    }

    @GetMapping("/notifications")
    @Operation(summary = "Consultar mis notificaciones y comunicados visibles")
    public List<NotificationResponse> notices() {
        return useCases.notices().stream().map(NotificationResponse::from).toList();
    }

    @PostMapping("/notifications/{id}/read")
    @Operation(summary = "Marcar una notificación como leída")
    public void read(@PathVariable UUID id) {
        useCases.read(id);
    }

    @PostMapping("/announcements")
    @Operation(summary = "Publicar un comunicado", description = "Solo jefatura.")
    public void publish(@RequestBody Announcement r) {
        useCases.publish(r);
    }
}
